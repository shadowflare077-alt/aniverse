import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { one, run } from './db.js';

export const JWT_SECRET = process.env.JWT_SECRET || 'dev-only-change-me';
export const TOKEN_TTL = process.env.TOKEN_TTL || '7d';

if (!process.env.JWT_SECRET && process.env.NODE_ENV === 'production') {
  throw new Error('JWT_SECRET must be set in production');
}

export const hashPassword = (pw) => bcrypt.hash(pw, 10);
export const checkPassword = (pw, hash) => bcrypt.compare(pw, hash);

export function signToken(user) {
  return jwt.sign({ sub: user.id, role: user.role, email: user.email }, JWT_SECRET, {
    expiresIn: TOKEN_TTL,
  });
}

export function publicUser(u) {
  if (!u) return null;
  return {
    id: u.id,
    email: u.email,
    name: u.name,
    role: u.role,
    avatar: u.avatar,
    createdAt: u.created_at,
  };
}

/** Resolve a bearer token. Sets req.user (may be null) and req.profileId. */
export async function attachUser(req, _res, next) {
  const header = req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : null;
  req.user = null;
  if (!token) return next();
  let payload;
  try {
    payload = jwt.verify(token, JWT_SECRET);
  } catch {
    return next(); // invalid token -> anonymous
  }
  try {
    req.user = (await one('SELECT * FROM users WHERE id = ?', payload.sub)) || null;
    next();
  } catch (err) {
    next(err);
  }
}

/** Resolve the active profile for the request (X-Profile-Id header or default). */
export async function attachProfile(req, _res, next) {
  req.profileId = null;
  if (!req.user) return next();
  try {
    const wanted = Number(req.headers['x-profile-id'] || 0);
    let profile = wanted
      ? await one('SELECT * FROM profiles WHERE id = ? AND user_id = ?', wanted, req.user.id)
      : null;
    if (!profile) {
      profile =
        (await one('SELECT * FROM profiles WHERE user_id = ? AND is_default = 1', req.user.id)) ||
        (await one('SELECT * FROM profiles WHERE user_id = ? ORDER BY id LIMIT 1', req.user.id));
    }
    if (!profile) {
      const id = await run(
        'INSERT INTO profiles (user_id, name, is_default) VALUES (?, ?, 1) RETURNING id',
        req.user.id,
        'Me'
      );
      profile = await one('SELECT * FROM profiles WHERE id = ?', id);
    }
    req.profileId = profile.id;
    req.profile = profile;
    next();
  } catch (err) {
    next(err);
  }
}

export function requireAuth(req, res, next) {
  if (!req.user) return res.status(401).json({ error: 'Authentication required' });
  next();
}

export function requireAdmin(req, res, next) {
  if (!req.user) return res.status(401).json({ error: 'Authentication required' });
  if (req.user.role !== 'ADMIN') return res.status(403).json({ error: 'Admin access required' });
  next();
}

/** Tiny in-memory rate limiter (per IP + route bucket). */
export function rateLimit({ windowMs = 60_000, max = 120 } = {}) {
  const hits = new Map();
  return (req, res, next) => {
    const key = `${req.ip}:${req.baseUrl}`;
    const now = Date.now();
    const entry = hits.get(key) || { count: 0, reset: now + windowMs };
    if (now > entry.reset) {
      entry.count = 0;
      entry.reset = now + windowMs;
    }
    entry.count += 1;
    hits.set(key, entry);
    if (entry.count > max) {
      res.set('Retry-After', String(Math.ceil((entry.reset - now) / 1000)));
      return res.status(429).json({ error: 'Too many requests, slow down' });
    }
    next();
  };
}
