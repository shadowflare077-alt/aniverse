import { Router } from 'express';
import { ah } from '../async-handler.js';
import nodemailer from 'nodemailer';

const router = Router();

let transporter = null;
function getTransporter() {
  if (transporter) return transporter;
  const user = process.env.SMTP_USER;
  const pass = process.env.SMTP_PASS;
  if (!user || !pass) return null;
  transporter = nodemailer.createTransport({
    host: process.env.SMTP_HOST || 'smtp.gmail.com',
    port: Number(process.env.SMTP_PORT || 587),
    secure: String(process.env.SMTP_SECURE || '').toLowerCase() === 'true',
    auth: { user, pass },
  });
  return transporter;
}

router.post('/', ah(async (req, res) => {
  const name = String(req.body?.name || '').trim().slice(0, 100);
  const email = String(req.body?.email || '').trim().slice(0, 200);
  const subject = String(req.body?.subject || 'Brijanime support').trim().slice(0, 150);
  const message = String(req.body?.message || '').trim().slice(0, 4000);

  if (!message) return res.status(400).json({ error: 'Message is required' });
  if (email && !/^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$/.test(email)) {
    return res.status(400).json({ error: 'Enter a valid email address' });
  }

  const t = getTransporter();
  if (!t) {
    return res.status(503).json({ error: 'Email is not set up on the server yet' });
  }

  const to = process.env.SUPPORT_EMAIL || process.env.SMTP_USER;
  const from = process.env.SMTP_USER;
  const text = [
    `From: ${name || 'Anonymous'} <${email || 'no-reply'}>`,
    `Subject: ${subject}`,
    '',
    message,
  ].join('\\n');

  await t.sendMail({
    from: `"Brijanime Support" <${from}>`,
    to,
    replyTo: email || undefined,
    subject: `[Brijanime] ${subject}`,
    text,
  });

  res.json({ message: 'Message sent. We will reply soon.' });
}));

export default router;
