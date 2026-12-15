import { Router } from 'express';
import { one, run, nowIso } from '../db.js';
import { requireAuth } from '../auth.js';
import { PLANS, createOrder, openOrder, orderView, supporterUntil } from '../premium.js';

const router = Router();

/**
 * Premium is granted only by the server, and only after an administrator marks
 * an order as PAID. The app shows the support screen and sends the payment
 * claim. It cannot switch premium on by itself.
 */

router.get('/status', (req, res) => {
  if (!req.user) return res.json({ supporter: false, premiumUntil: null, pendingOrder: null });
  const open = openOrder(req.user.id);
  const premiumUntil = supporterUntil(req.user);
  res.json({
    supporter: !!premiumUntil,
    premiumUntil,
    pendingOrder: open ? orderView(open) : null,
  });
});

/** Step 1: make an order so the payment carries a code we can check. */
router.post('/start', requireAuth, (req, res) => {
  const planId = String(req.body?.plan || 'monthly').toLowerCase();
  if (!PLANS[planId]) return res.status(400).json({ error: 'Unknown plan' });

  const order = openOrder(req.user.id, planId) || createOrder(req.user.id, planId);
  res.status(201).json(orderView(order));
});

/** Step 2: the user says "I paid" and gives the UPI reference (UTR) number. */
router.post('/claim', requireAuth, (req, res) => {
  const utr = String(req.body?.utr || '').trim().toUpperCase();
  if (!/^[A-Z0-9]{6,30}$/.test(utr)) {
    return res.status(400).json({ error: 'Enter the UPI reference (UTR) number from your payment app' });
  }

  const reference = String(req.body?.reference || '').trim().toUpperCase();
  const order = reference
    ? one('SELECT * FROM premium_orders WHERE reference = ? AND user_id = ?', reference, req.user.id)
    : openOrder(req.user.id);
  if (!order) return res.status(404).json({ error: 'Start a plan before you send a payment' });
  if (order.status === 'PAID') return res.status(409).json({ error: 'This order is already paid' });

  const used = one('SELECT id FROM premium_orders WHERE utr = ? AND id <> ?', utr, order.id);
  if (used) return res.status(409).json({ error: 'That UPI reference is already used on another order' });

  run("UPDATE premium_orders SET status = 'CLAIMED', utr = ?, claimed_at = ? WHERE id = ?", utr, nowIso(), order.id);
  res.json({
    message: 'Payment sent for checking. Premium turns on after we check it.',
    reference: order.reference,
    status: 'CLAIMED',
  });
});

export default router;
