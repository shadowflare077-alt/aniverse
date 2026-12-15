import crypto from 'node:crypto';
import { one, run, nowIso } from './db.js';

/* Premium plans. Amount is in whole rupees. */
export const PLANS = {
  monthly: { id: 'monthly', name: 'Monthly', amountInr: 99, days: 30 },
  yearly: { id: 'yearly', name: 'Yearly', amountInr: 799, days: 365 },
};

/** Where the money goes. Override with env vars in production. */
export const SUPPORT = {
  upiId: process.env.SUPPORT_UPI_ID || 'aniverse@upi',
  upiName: process.env.SUPPORT_UPI_NAME || 'Brijanime',
  email: process.env.SUPPORT_EMAIL || 'support@aniverse.app',
};

const DAY_MS = 24 * 60 * 60 * 1000;
const REF_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

/** Short code the user puts in the UPI note, for example AV-7K2QPD. */
export function newReference() {
  let code = '';
  for (const byte of crypto.randomBytes(6)) code += REF_ALPHABET[byte % REF_ALPHABET.length];
  return `AV-${code}`;
}

/** End of the paid period while it is still running, otherwise null. */
export function supporterUntil(user) {
  const until = user?.premium_until;
  return until && Date.parse(until) > Date.now() ? until : null;
}

/** Newest order the user can still pay, for one plan or for all plans. */
export async function openOrder(userId, plan) {
  const where = "user_id = ? AND status IN ('PENDING', 'CLAIMED')";
  return plan
    ? one(`SELECT * FROM premium_orders WHERE ${where} AND plan = ? ORDER BY id DESC LIMIT 1`, userId, plan)
    : one(`SELECT * FROM premium_orders WHERE ${where} ORDER BY id DESC LIMIT 1`, userId);
}

export function orderView(order) {
  return {
    id: order.id,
    plan: order.plan,
    amountInr: order.amount_inr,
    reference: order.reference,
    status: order.status,
    utr: order.utr || null,
    createdAt: order.created_at,
    premiumUntil: order.premium_until || null,
  };
}

export async function createOrder(userId, planId) {
  const plan = PLANS[planId];
  let reference = newReference();
  while (await one('SELECT id FROM premium_orders WHERE reference = ?', reference)) reference = newReference();
  const id = await run(
    'INSERT INTO premium_orders (user_id, plan, amount_inr, reference) VALUES (?, ?, ?, ?) RETURNING id',
    userId,
    plan.id,
    plan.amountInr,
    reference
  );
  return one('SELECT * FROM premium_orders WHERE id = ?', id);
}

/** Add the paid days on top of the running period, never on top of a past date. */
export async function grantPremium(order) {
  const plan = PLANS[order.plan];
  const user = await one('SELECT * FROM users WHERE id = ?', order.user_id);
  const base = Math.max(Date.now(), Date.parse(user.premium_until || '') || 0);
  const until = new Date(base + plan.days * DAY_MS).toISOString();
  await run('UPDATE users SET premium_until = ? WHERE id = ?', until, user.id);
  await run(
    "UPDATE premium_orders SET status = 'PAID', paid_at = ?, premium_until = ? WHERE id = ?",
    nowIso(),
    until,
    order.id
  );
  await run(
    'INSERT INTO notifications (user_id, title, body) VALUES (?, ?, ?)',
    user.id,
    'Premium is active',
    `Ads are off until ${until.slice(0, 10)}. Thank you for the support.`
  );
  return until;
}
