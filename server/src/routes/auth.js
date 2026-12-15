import { Router } from 'express';
import crypto from 'node:crypto';
import { one, q, run } from '../db.js';
import {
  checkPassword,
  hashPassword,
  publicUser,
  requireAuth,
  signToken,
} from '../auth.js';

const router = Router();
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function validPassword(pw) {
  return typeof pw === 'string' && pw.length >= 8;
}

function createSession(user) {
  run(
    `INSERT INTO notifications (user_id, title, body) VALUES (?, ?, ?)`,
    user.id,
    'Welcome to AniVerse',
    'Your account is ready. Start watching now.'
  );
  return { token: signToken(user), user: publicUser(user) };
}

router.post('/register', async (req, res) => {
  const { email, password, name } = req.body || {};
  if (!EMAIL_RE.test(email || '')) return res.status(400).json({ error: 'A valid email is required' });
  if (!validPassword(password)) return res.status(400).json({ error: 'Password must be at least 8 characters' });
  const exists = one('SELECT id FROM users WHERE email = ?', String(email).toLowerCase());
  if (exists) return res.status(409).json({ error: 'Email already registered' });

  const hash = await hashPassword(password);
  const info = run(
    'INSERT INTO users (email, password_hash, name) VALUES (?, ?, ?)',
    String(email).toLowerCase(),
    hash,
    name || String(email).split('@')[0]
  );
  const user = one('SELECT * FROM users WHERE id = ?', Number(info.lastInsertRowid));
  run('INSERT INTO profiles (user_id, name, is_default) VALUES (?, ?, 1)', user.id, user.name || 'Me');
  res.status(201).json(createSession(user));
});

router.post('/login', async (req, res) => {
  const { email, password } = req.body || {};
  const user = one('SELECT * FROM users WHERE email = ?', String(email || '').toLowerCase());
  if (!user) return res.status(401).json({ error: 'Invalid email or password' });
  const ok = await checkPassword(String(password || ''), user.password_hash);
  if (!ok) return res.status(401).json({ error: 'Invalid email or password' });
  res.json({ token: signToken(user), user: publicUser(user) });
});

router.post('/forgot-password', (req, res) => {
  const email = String(req.body?.email || '').toLowerCase();
  const user = one('SELECT * FROM users WHERE email = ?', email);
  const message = 'If that email exists, a reset link has been sent.';
  if (!user) return res.json({ message });

  const token = crypto.randomBytes(24).toString('hex');
  const expires = Date.now() + 1000 * 60 * 30;
  run('UPDATE users SET reset_token = ?, reset_expires = ? WHERE id = ?', token, expires, user.id);
  // In production an email provider sends this link. Dev mode returns it directly.
  const expose = process.env.EXPOSE_RESET_TOKEN !== 'false';
  res.json({ message, ...(expose ? { resetToken: token, expiresAt: expires } : {}) });
});

router.post('/reset-password', async (req, res) => {
  const { token, password } = req.body || {};
  if (!token) return res.status(400).json({ error: 'Reset token required' });
  if (!validPassword(password)) return res.status(400).json({ error: 'Password must be at least 8 characters' });
  const user = one('SELECT * FROM users WHERE reset_token = ?', token);
  if (!user || !user.reset_expires || Number(user.reset_expires) < Date.now()) {
    return res.status(400).json({ error: 'Reset token is invalid or expired' });
  }
  const hash = await hashPassword(password);
  run('UPDATE users SET password_hash = ?, reset_token = NULL, reset_expires = NULL WHERE id = ?', hash, user.id);
  res.json({ message: 'Password updated. You can log in now.' });
});

router.get('/me', requireAuth, (req, res) => {
  const profiles = q('SELECT * FROM profiles WHERE user_id = ? ORDER BY is_default DESC, id', req.user.id);
  const watchlistCount = one('SELECT COUNT(*) AS c FROM watchlist WHERE user_id = ?', req.user.id).c;
  const watchedCount = one('SELECT COUNT(*) AS c FROM history WHERE user_id = ?', req.user.id).c;
  res.json({
    user: publicUser(req.user),
    profiles: profiles.map((p) => ({
      id: p.id,
      name: p.name,
      avatar: p.avatar,
      isKids: !!p.is_kids,
      isDefault: !!p.is_default,
    })),
    activeProfileId: req.profileId,
    stats: { watchlistCount, watchedCount },
  });
});

router.patch('/me', requireAuth, (req, res) => {
  const { name, avatar } = req.body || {};
  if (name !== undefined) run('UPDATE users SET name = ? WHERE id = ?', String(name).slice(0, 60), req.user.id);
  if (avatar !== undefined) run('UPDATE users SET avatar = ? WHERE id = ?', String(avatar), req.user.id);
  res.json({ user: publicUser(one('SELECT * FROM users WHERE id = ?', req.user.id)) });
});

router.post('/change-password', requireAuth, async (req, res) => {
  const { currentPassword, newPassword } = req.body || {};
  if (!validPassword(newPassword)) return res.status(400).json({ error: 'New password must be at least 8 characters' });
  const fresh = one('SELECT * FROM users WHERE id = ?', req.user.id);
  if (!(await checkPassword(String(currentPassword || ''), fresh.password_hash))) {
    return res.status(401).json({ error: 'Current password is wrong' });
  }
  run('UPDATE users SET password_hash = ? WHERE id = ?', await hashPassword(newPassword), fresh.id);
  res.json({ message: 'Password changed' });
});

router.delete('/account', requireAuth, async (req, res) => {
  const fresh = one('SELECT * FROM users WHERE id = ?', req.user.id);
  if (!fresh) return res.status(404).json({ error: 'Account not found' });
  const ok = await checkPassword(String(req.body?.password || ''), fresh.password_hash);
  if (!ok) return res.status(401).json({ error: 'Password is wrong' });
  // Profiles, watchlist, history, ratings and notifications cascade with the user.
  run('DELETE FROM users WHERE id = ?', fresh.id);
  res.json({ message: 'Account deleted' });
});

router.post('/logout', requireAuth, (_req, res) => res.json({ message: 'Logged out' }));

router.get('/profiles', requireAuth, (req, res) => {
  res.json(
    q('SELECT id, name, avatar, is_kids AS isKids, is_default AS isDefault FROM profiles WHERE user_id = ?', req.user.id)
  );
});

router.post('/profiles', requireAuth, (req, res) => {
  const name = String(req.body?.name || '').trim();
  if (!name) return res.status(400).json({ error: 'Profile name required' });
  const count = one('SELECT COUNT(*) AS c FROM profiles WHERE user_id = ?', req.user.id).c;
  if (count >= 5) return res.status(400).json({ error: 'Maximum 5 profiles per account' });
  const info = run(
    'INSERT INTO profiles (user_id, name, avatar, is_kids) VALUES (?, ?, ?, ?)',
    req.user.id,
    name.slice(0, 30),
    req.body?.avatar || null,
    req.body?.isKids ? 1 : 0
  );
  res.status(201).json({ id: Number(info.lastInsertRowid), name, isKids: !!req.body?.isKids });
});

router.delete('/profiles/:id', requireAuth, (req, res) => {
  const profile = one('SELECT * FROM profiles WHERE id = ? AND user_id = ?', Number(req.params.id), req.user.id);
  if (!profile) return res.status(404).json({ error: 'Profile not found' });
  if (profile.is_default) return res.status(400).json({ error: 'Cannot delete the default profile' });
  run('DELETE FROM profiles WHERE id = ?', profile.id);
  res.json({ message: 'Profile deleted' });
});

export default router;
