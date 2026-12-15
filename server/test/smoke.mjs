/**
 * End-to-end smoke test for the AniVerse API.
 * Needs a PostgreSQL database. Set TEST_DATABASE_URL to a disposable database:
 * the test clears its public schema, starts the real server on a temp upload
 * folder, then exercises auth, catalog, watchlist, progress, ratings, reports,
 * premium and admin permissions.
 * Run: TEST_DATABASE_URL=postgres://... npm test  (from the server folder)
 */
import { spawn } from 'node:child_process';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import pg from 'pg';

const TEST_DATABASE_URL = process.env.TEST_DATABASE_URL;
if (!TEST_DATABASE_URL) {
  console.error('TEST_DATABASE_URL is required (use a disposable PostgreSQL database).');
  process.exit(1);
}

const isLocalDb = /(^|@)(localhost|127\.0\.0\.1|\[::1\])(:|\/|$)/.test(TEST_DATABASE_URL);
const testPool = new pg.Pool({
  connectionString: TEST_DATABASE_URL,
  ssl: isLocalDb ? false : { rejectUnauthorized: false },
  max: 2,
});
await testPool.query('DROP SCHEMA public CASCADE; CREATE SCHEMA public;');

const PORT = 4199;
const BASE = `http://127.0.0.1:${PORT}`;
const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'aniverse-test-'));

const child = spawn(process.execPath, ['src/index.js'], {
  cwd: process.cwd(),
  env: {
    ...process.env,
    PORT: String(PORT),
    DATABASE_URL: TEST_DATABASE_URL,
    UPLOAD_DIR: path.join(dataDir, 'uploads'),
    HLS_DIR: path.join(dataDir, 'hls'),
    JWT_SECRET: 'test-secret',
    NODE_ENV: 'test',
  },
  stdio: ['ignore', 'pipe', 'pipe'],
});
child.stdout.on('data', (d) => process.stdout.write(`[server] ${d}`));
child.stderr.on('data', (d) => process.stderr.write(`[server] ${d}`));

const wait = (ms) => new Promise((r) => setTimeout(r, ms));

async function waitForServer() {
  for (let i = 0; i < 60; i += 1) {
    try {
      const res = await fetch(`${BASE}/api/health`);
      if (res.ok) return;
    } catch {
      /* not up yet */
    }
    await wait(200);
  }
  throw new Error('Server did not start');
}

let passed = 0;
function check(name, cond, extra = '') {
  assert.ok(cond, `${name} ${extra}`);
  passed += 1;
  console.log(`  ok - ${name}`);
}

async function call(pathname, { method = 'GET', body, token, profileId, form } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (profileId) headers['X-Profile-Id'] = String(profileId);
  if (body) headers['Content-Type'] = 'application/json';
  const res = await fetch(`${BASE}${pathname}`, {
    method,
    headers,
    body: form ? form : body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data = {};
  try {
    data = text ? JSON.parse(text) : {};
  } catch {
    data = { raw: text };
  }
  return { status: res.status, data };
}

try {
  await waitForServer();
  console.log('API is up. Running checks...');

  // health
  const health = await call('/api/health');
  check('health endpoint', health.status === 200 && health.data.status === 'ok');

  // seed
  const homeAnon = await call('/api/catalog/home');
  check('seeded catalog has titles', homeAnon.data.trending.length >= 4, `got ${homeAnon.data.trending.length}`);

  // registration validation
  const badReg = await call('/api/auth/register', { method: 'POST', body: { email: 'nope', password: '123' } });
  check('rejects invalid registration', badReg.status === 400);

  const email = `tester${Date.now()}@example.com`;
  const reg = await call('/api/auth/register', { method: 'POST', body: { email, password: 'StrongPass123', name: 'Tester' } });
  check('registers a user and returns a token', reg.status === 201 && !!reg.data.token);
  const token = reg.data.token;

  const dupe = await call('/api/auth/register', { method: 'POST', body: { email, password: 'StrongPass123' } });
  check('rejects duplicate email', dupe.status === 409);

  const login = await call('/api/auth/login', { method: 'POST', body: { email, password: 'StrongPass123' } });
  check('logs in', login.status === 200 && !!login.data.token);
  const wrongLogin = await call('/api/auth/login', { method: 'POST', body: { email, password: 'wrong-password' } });
  check('rejects wrong password', wrongLogin.status === 401);

  const me = await call('/api/auth/me', { token });
  check('returns the profile and default profile id', me.status === 200 && me.data.profiles.length === 1);
  const profileId = me.data.activeProfileId;

  // forgot / reset password
  const forgot = await call('/api/auth/forgot-password', { method: 'POST', body: { email } });
  check('issues a reset token', forgot.status === 200 && !!forgot.data.resetToken);
  const reset = await call('/api/auth/reset-password', {
    method: 'POST',
    body: { token: forgot.data.resetToken, password: 'NewStrongPass123' },
  });
  check('resets the password', reset.status === 200);
  const loginNew = await call('/api/auth/login', { method: 'POST', body: { email, password: 'NewStrongPass123' } });
  check('logs in with the new password', loginNew.status === 200);

  // catalog browse + filters + search
  const browse = await call('/api/catalog/titles?genre=Action&sort=latest&limit=5');
  check('filters by genre', browse.status === 200 && browse.data.items.every((i) => i.genres.includes('Action')));
  const search = await call('/api/catalog/titles?q=Blade');
  check('searches titles', search.data.items.length >= 1);
  const suggest = await call('/api/catalog/search/suggest?q=neo');
  check('search suggestions', suggest.data.titles.length >= 1);

  const trending = homeAnon.data.trending[0];
  const detail = await call(`/api/catalog/titles/${trending.id}`);
  check('title detail has seasons and episodes', detail.status === 200 && detail.data.episodes.length + detail.data.seasons.length > 0);
  const episodeId = detail.data.seasons[0]?.episodes[0]?.id || detail.data.episodes[0].id;

  // watchlist
  const add = await call('/api/library/watchlist', { method: 'POST', body: { titleId: trending.id }, token, profileId });
  check('adds to watchlist', add.status === 201);
  const list = await call('/api/library/watchlist', { token, profileId });
  check('lists watchlist', list.data.length === 1 && list.data[0].id === trending.id);
  const remove = await call(`/api/library/watchlist/${trending.id}`, { method: 'DELETE', token, profileId });
  check('removes from watchlist', remove.status === 200);
  const list2 = await call('/api/library/watchlist', { token, profileId });
  check('watchlist is empty after removal', list2.data.length === 0);

  // playback + progress
  const play = await call(`/api/library/play/${episodeId}`, { token, profileId });
  check('play endpoint returns a source', play.status === 200 && (play.data.videoUrl || play.data.hlsUrl));
  const progress = await call('/api/library/progress', {
    method: 'POST',
    body: { episodeId, positionSec: 120, durationSec: 600 },
    token,
    profileId,
  });
  check('saves progress', progress.status === 200);
  const homeAuthed = await call('/api/catalog/home', { token, profileId });
  check('continue watching shows the title', homeAuthed.data.continueWatching.length === 1);
  check('continue watching percent is correct', homeAuthed.data.continueWatching[0].progress.percent === 20);

  // A second episode of the same show must not add a second row for the title.
  const secondEpisodeId =
    detail.data.seasons[0]?.episodes?.[1]?.id || detail.data.episodes?.[1]?.id || null;
  if (secondEpisodeId) {
    await call('/api/library/progress', {
      method: 'POST',
      body: { episodeId: secondEpisodeId, positionSec: 30, durationSec: 600 },
      token,
      profileId,
    });
    const homeDedup = await call('/api/catalog/home', { token, profileId });
    check('continue watching has one row per title', homeDedup.data.continueWatching.length === 1);
    check(
      'continue watching shows the newest episode',
      homeDedup.data.continueWatching[0].progress.episodeId === secondEpisodeId
    );
    const historyDedup = await call('/api/library/history', { token, profileId });
    check('history has one row per title', historyDedup.data.length === 1);
  } else {
    console.log('  skip - title has only one episode');
  }
  check('recommendations exist', homeAuthed.data.recommended.length > 0);
  const resume = await call(`/api/library/play/${episodeId}`, { token, profileId });
  check('resumes from saved position', resume.data.resumeAtSec === 120);

  // ratings + reports
  const rate = await call('/api/library/ratings', { method: 'POST', body: { titleId: trending.id, score: 9 }, token });
  check('saves a rating', rate.status === 200);
  const report = await call('/api/library/reports', { method: 'POST', body: { titleId: trending.id, reason: 'Broken subtitles' }, token });
  check('submits a report', report.status === 201);

  // admin permissions
  const adminStatsAsUser = await call('/api/admin/stats', { token });
  check('blocks non-admin from admin API', adminStatsAsUser.status === 403);
  const anonAdmin = await call('/api/admin/titles');
  check('blocks anonymous from admin API', anonAdmin.status === 401);

  const adminLogin = await call('/api/auth/login', { method: 'POST', body: { email: 'admin@aniverse.app', password: 'Admin@12345' } });
  check('seeded admin can log in', adminLogin.status === 200 && adminLogin.data.user.role === 'ADMIN');
  const adminToken = adminLogin.data.token;

  const stats = await call('/api/admin/stats', { token: adminToken });
  check('admin stats return counts', stats.status === 200 && stats.data.totalTitles >= 4);

  // admin CRUD
  const created = await call('/api/admin/titles', {
    method: 'POST',
    token: adminToken,
    body: { title: 'Test Show', type: 'ANIME', year: 2026, language: 'Japanese', status: 'PUBLISHED', genreIds: [1] },
  });
  check('admin creates a title', created.status === 201 && created.data.id);
  const newId = created.data.id;
  const season = await call(`/api/admin/titles/${newId}/seasons`, { method: 'POST', token: adminToken, body: { number: 1 } });
  check('admin adds a season', season.status === 201);
  const ep = await call('/api/admin/episodes', {
    method: 'POST',
    token: adminToken,
    body: { titleId: newId, seasonId: season.data.id, number: 1, name: 'Pilot', videoUrl: '/media/videos/demo.mp4', durationSec: 300 },
  });
  check('admin adds an episode', ep.status === 201);
  const patched = await call(`/api/admin/titles/${newId}`, { method: 'PATCH', token: adminToken, body: { status: 'DRAFT' } });
  check('admin unpublishes a title', patched.data.status === 'DRAFT');
  const hidden = await call(`/api/catalog/titles/${newId}`);
  check('draft title is hidden from the public API', hidden.status === 404);
  const users = await call('/api/admin/users', { token: adminToken });
  check('admin lists users', users.data.length >= 2);
  const reports = await call('/api/admin/reports', { token: adminToken });
  check('admin sees the submitted report', reports.data.some((r) => r.reason === 'Broken subtitles'));
  const media = await call('/api/admin/media', { token: adminToken });
  check('admin lists media assets', media.status === 200);
  const deleted = await call(`/api/admin/titles/${newId}`, { method: 'DELETE', token: adminToken });
  check('admin deletes a title', deleted.status === 200);

  // profiles
  const newProfile = await call('/api/auth/profiles', { method: 'POST', token, body: { name: 'Kids', isKids: true } });
  check('creates a second profile', newProfile.status === 201);

  // account deletion
  const delEmail = `delete${Date.now()}@example.com`;
  const delReg = await call('/api/auth/register', {
    method: 'POST',
    body: { email: delEmail, password: 'StrongPass123', name: 'Delete Me' },
  });
  check('registers a user for deletion', delReg.status === 201 && !!delReg.data.token);
  const delWrong = await call('/api/auth/account', {
    method: 'DELETE',
    body: { password: 'not-my-password' },
    token: delReg.data.token,
  });
  check('account deletion needs the right password', delWrong.status === 401);
  const delAnon = await call('/api/auth/account', { method: 'DELETE', body: { password: 'StrongPass123' } });
  check('account deletion needs a login', delAnon.status === 401);
  const delOk = await call('/api/auth/account', {
    method: 'DELETE',
    body: { password: 'StrongPass123' },
    token: delReg.data.token,
  });
  check('deletes the account', delOk.status === 200);
  const delLogin = await call('/api/auth/login', {
    method: 'POST',
    body: { email: delEmail, password: 'StrongPass123' },
  });
  check('deleted account cannot log in', delLogin.status === 401);

  // premium: only the server can turn it on, and only after an admin marks it paid
  const anonPremium = await call('/api/premium/status');
  check('anonymous status is not premium', anonPremium.data.supporter === false);
  const startFree = await call('/api/premium/status', { token });
  check('new account has no premium', startFree.data.supporter === false && startFree.data.premiumUntil === null);
  const order = await call('/api/premium/start', { method: 'POST', token, body: { plan: 'monthly' } });
  check('starts a premium order', order.status === 201 && /^AV-[A-Z0-9]{6}$/.test(order.data.reference));
  check('order price comes from the server', order.data.amountInr === 99 && order.data.status === 'PENDING');
  const noUtr = await call('/api/premium/claim', { method: 'POST', token, body: { reference: order.data.reference } });
  check('claim needs a UTR number', noUtr.status === 400);
  const claim = await call('/api/premium/claim', {
    method: 'POST',
    token,
    body: { reference: order.data.reference, utr: '412345678901' },
  });
  check('claim marks the order for checking', claim.status === 200 && claim.data.status === 'CLAIMED');
  const stillFree = await call('/api/premium/status', { token });
  check('claim alone does not unlock premium', stillFree.data.supporter === false);
  const adminClaimed = await call('/api/admin/premium/orders?status=CLAIMED', { token: adminToken });
  check('admin sees the waiting payment', adminClaimed.data.some((o) => o.reference === order.data.reference && o.utr === '412345678901'));
  const userCannotApprove = await call(`/api/admin/premium/orders/${order.data.id}`, {
    method: 'PATCH',
    token,
    body: { status: 'PAID' },
  });
  check('user cannot approve a payment', userCannotApprove.status === 403);
  const approve = await call(`/api/admin/premium/orders/${order.data.id}`, {
    method: 'PATCH',
    token: adminToken,
    body: { status: 'PAID' },
  });
  check('admin marks the payment paid', approve.status === 200 && Date.parse(approve.data.premiumUntil) > Date.now());
  const paid = await call('/api/premium/status', { token });
  check('server reports premium after approval', paid.data.supporter === true);
  const secondOrder = await call('/api/premium/start', { method: 'POST', token, body: { plan: 'yearly' } });
  const reuseUtr = await call('/api/premium/claim', {
    method: 'POST',
    token,
    body: { reference: secondOrder.data.reference, utr: '412345678901' },
  });
  check('one UTR cannot pay two orders', reuseUtr.status === 409);
  const reject = await call(`/api/admin/premium/orders/${secondOrder.data.id}`, {
    method: 'PATCH',
    token: adminToken,
    body: { status: 'REJECTED' },
  });
  check('admin rejects a bad order', reject.status === 200);

  // admin dashboard assets are served
  const adminPage = await fetch(`${BASE}/admin/`);
  check('serves the admin dashboard', adminPage.status === 200);
  const images = await fetch(`${BASE}/images/poster-1.jpg`);
  check('serves poster images', images.status === 200);

  console.log(`\nAll ${passed} checks passed.`);
} catch (err) {
  console.error('\nTEST FAILED:', err.message);
  process.exitCode = 1;
} finally {
  child.kill('SIGTERM');
  await wait(300);
  try {
    await testPool.query('DROP SCHEMA public CASCADE; CREATE SCHEMA public;');
  } catch {
    /* best effort cleanup */
  }
  await testPool.end();
  fs.rmSync(dataDir, { recursive: true, force: true });
  process.exit(process.exitCode || 0);
}
