import { Router } from 'express';
import multer from 'multer';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { one, q, run } from '../db.js';
import { ah } from '../async-handler.js';
import { requireAdmin } from '../auth.js';
import { getTitleDetail } from '../catalog-helpers.js';
import { transcodeToHls } from '../media.js';
import { grantPremium, orderView } from '../premium.js';

const router = Router();
router.use(requireAdmin);

export const UPLOAD_DIR = path.resolve(process.env.UPLOAD_DIR || 'storage/uploads');
fs.mkdirSync(path.join(UPLOAD_DIR, 'images'), { recursive: true });
fs.mkdirSync(path.join(UPLOAD_DIR, 'videos'), { recursive: true });

const ALLOWED_IMAGE = ['image/jpeg', 'image/png', 'image/webp'];
const ALLOWED_VIDEO = ['video/mp4', 'video/quicktime', 'video/x-matroska', 'video/webm', 'video/x-msvideo'];

const storage = multer.diskStorage({
  destination: (req, _file, cb) => {
    const kind = req.query.kind === 'image' ? 'images' : 'videos';
    cb(null, path.join(UPLOAD_DIR, kind));
  },
  filename: (_req, file, cb) => {
    const ext = path.extname(file.originalname).toLowerCase().replace(/[^.a-z0-9]/g, '') || '.bin';
    cb(null, `${Date.now()}-${crypto.randomBytes(6).toString('hex')}${ext}`);
  },
});

const upload = multer({
  storage,
  limits: { fileSize: 5 * 1024 * 1024 * 1024 }, // 5 GB
  fileFilter: (req, file, cb) => {
    if (req.query.kind === 'image') {
      if (!ALLOWED_IMAGE.includes(file.mimetype)) return cb(new Error('Only JPG, PNG or WebP images are allowed'));
      return cb(null, true);
    }
    if (!ALLOWED_VIDEO.includes(file.mimetype)) return cb(new Error('Only MP4/MOV/MKV/WebM/AVI videos are allowed'));
    cb(null, true);
  },
});

const num = (v) => (v === undefined || v === null || v === '' ? null : Number(v));

/* ---------------------------------- stats --------------------------------- */
router.get('/stats', ah(async (_req, res) => {
  const totalUsers = (await one('SELECT COUNT(*) AS c FROM users')).c;
  const totalTitles = (await one('SELECT COUNT(*) AS c FROM titles')).c;
  const publishedTitles = (await one("SELECT COUNT(*) AS c FROM titles WHERE status = 'PUBLISHED'")).c;
  const totalEpisodes = (await one('SELECT COUNT(*) AS c FROM episodes')).c;
  const totalViews = (await one('SELECT COALESCE(SUM(views),0) AS c FROM titles')).c;
  const openReports = (await one("SELECT COUNT(*) AS c FROM reports WHERE status = 'OPEN'")).c;
  const newUsers7d = (
    await one("SELECT COUNT(*) AS c FROM users WHERE created_at >= NOW() - INTERVAL '7 days'")
  ).c;
  const topTitles = await q(
    'SELECT id, title, views, poster_url AS posterUrl FROM titles ORDER BY views DESC LIMIT 8'
  );
  res.json({ totalUsers, totalTitles, publishedTitles, totalEpisodes, totalViews, openReports, newUsers7d, topTitles });
}));

/* --------------------------------- genres --------------------------------- */
router.get('/genres', ah(async (_req, res) => res.json(await q('SELECT * FROM genres ORDER BY name'))));
router.post('/genres', ah(async (req, res) => {
  const name = String(req.body?.name || '').trim();
  if (!name) return res.status(400).json({ error: 'Genre name required' });
  try {
    const info = await run('INSERT INTO genres (name) VALUES (?) RETURNING id', name);
    res.status(201).json({ id: Number(info.lastInsertRowid), name });
  } catch (err) {
    if (err.code === '23505') return res.status(409).json({ error: 'Genre already exists' });
    throw err;
  }
}));
router.delete('/genres/:id', ah(async (req, res) => {
  await run('DELETE FROM genres WHERE id = ?', Number(req.params.id));
  res.json({ message: 'Genre deleted' });
}));

/* --------------------------------- titles --------------------------------- */
router.get('/titles', ah(async (req, res) => {
  const term = String(req.query.q || '');
  const rows = await q(
    `SELECT t.*, (SELECT string_agg(g.name, ',') FROM title_genres tg JOIN genres g ON g.id = tg.genre_id
      WHERE tg.title_id = t.id) AS genre_names,
      (SELECT COUNT(*) FROM episodes e WHERE e.title_id = t.id) AS episode_count
      FROM titles t WHERE t.title ILIKE ? ORDER BY t.created_at DESC LIMIT 200`,
    `%${term}%`
  );
  res.json(
    rows.map((r) => ({
      id: r.id,
      type: r.type,
      title: r.title,
      description: r.description,
      posterUrl: r.poster_url,
      bannerUrl: r.banner_url,
      year: r.year,
      language: r.language,
      rating: r.rating,
      ageRating: r.age_rating,
      status: r.status,
      featured: !!r.featured,
      views: r.views,
      genres: r.genre_names ? r.genre_names.split(',') : [],
      episodeCount: r.episode_count,
      createdAt: r.created_at,
    }))
  );
}));

async function syncGenres(titleId, genreIds) {
  await run('DELETE FROM title_genres WHERE title_id = ?', titleId);
  for (const id of genreIds || []) {
    if (await one('SELECT id FROM genres WHERE id = ?', Number(id))) {
      await run(
        'INSERT INTO title_genres (title_id, genre_id) VALUES (?, ?) ON CONFLICT DO NOTHING',
        titleId,
        Number(id)
      );
    }
  }
}

router.post('/titles', ah(async (req, res) => {
  const b = req.body || {};
  if (!String(b.title || '').trim()) return res.status(400).json({ error: 'Title is required' });
  const info = await run(
    `INSERT INTO titles (type, title, description, poster_url, banner_url, year, language, rating, age_rating, status, featured)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id`,
    (b.type || 'ANIME').toUpperCase(),
    String(b.title).trim(),
    b.description || null,
    b.posterUrl || null,
    b.bannerUrl || null,
    num(b.year),
    b.language || null,
    num(b.rating) || 0,
    b.ageRating || 'PG',
    b.status === 'PUBLISHED' ? 'PUBLISHED' : 'DRAFT',
    b.featured ? 1 : 0
  );
  const id = Number(info.lastInsertRowid);
  await syncGenres(id, b.genreIds);
  res.status(201).json(await getTitleDetail(id));
}));

router.patch('/titles/:id', ah(async (req, res) => {
  const id = Number(req.params.id);
  const current = await one('SELECT * FROM titles WHERE id = ?', id);
  if (!current) return res.status(404).json({ error: 'Title not found' });
  const b = req.body || {};
  await run(
    `UPDATE titles SET type = ?, title = ?, description = ?, poster_url = ?, banner_url = ?, year = ?,
       language = ?, rating = ?, age_rating = ?, status = ?, featured = ?, updated_at = CURRENT_TIMESTAMP
     WHERE id = ?`,
    (b.type ?? current.type).toUpperCase(),
    b.title ?? current.title,
    b.description ?? current.description,
    b.posterUrl ?? current.poster_url,
    b.bannerUrl ?? current.banner_url,
    b.year !== undefined ? num(b.year) : current.year,
    b.language ?? current.language,
    b.rating !== undefined ? num(b.rating) : current.rating,
    b.ageRating ?? current.age_rating,
    b.status ?? current.status,
    b.featured !== undefined ? (b.featured ? 1 : 0) : current.featured,
    id
  );
  if (b.genreIds) await syncGenres(id, b.genreIds);
  res.json(await getTitleDetail(id));
}));

router.delete('/titles/:id', ah(async (req, res) => {
  await run('DELETE FROM titles WHERE id = ?', Number(req.params.id));
  res.json({ message: 'Title deleted' });
}));

/* --------------------------------- seasons -------------------------------- */
router.post('/titles/:id/seasons', ah(async (req, res) => {
  const titleId = Number(req.params.id);
  const number = Number(req.body?.number);
  if (!(number > 0)) return res.status(400).json({ error: 'Season number required' });
  try {
    const info = await run(
      'INSERT INTO seasons (title_id, number, name) VALUES (?, ?, ?) RETURNING id',
      titleId,
      number,
      req.body?.name || `Season ${number}`
    );
    res.status(201).json({ id: Number(info.lastInsertRowid), number, name: req.body?.name || `Season ${number}` });
  } catch (err) {
    if (err.code === '23505') return res.status(409).json({ error: 'Season already exists' });
    throw err;
  }
}));

router.delete('/seasons/:id', ah(async (req, res) => {
  await run('DELETE FROM seasons WHERE id = ?', Number(req.params.id));
  res.json({ message: 'Season deleted' });
}));

/* -------------------------------- episodes -------------------------------- */
router.get('/titles/:id/episodes', ah(async (req, res) => {
  res.json(await q('SELECT * FROM episodes WHERE title_id = ? ORDER BY number', Number(req.params.id)));
}));

router.post('/episodes', ah(async (req, res) => {
  const b = req.body || {};
  const titleId = Number(b.titleId);
  if (!(await one('SELECT id FROM titles WHERE id = ?', titleId))) {
    return res.status(404).json({ error: 'Title not found' });
  }
  const info = await run(
    `INSERT INTO episodes (title_id, season_id, number, name, description, thumbnail_url, duration_sec,
       video_url, hls_url, subtitles, audios, published)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id`,
    titleId,
    num(b.seasonId),
    Number(b.number) || 1,
    String(b.name || 'Episode').slice(0, 200),
    b.description || null,
    b.thumbnailUrl || null,
    Number(b.durationSec) || 0,
    b.videoUrl || null,
    b.hlsUrl || null,
    JSON.stringify(b.subtitles || []),
    JSON.stringify(b.audios || []),
    b.published === false ? 0 : 1
  );
  res.status(201).json({ id: Number(info.lastInsertRowid) });
}));

router.patch('/episodes/:id', ah(async (req, res) => {
  const id = Number(req.params.id);
  const e = await one('SELECT * FROM episodes WHERE id = ?', id);
  if (!e) return res.status(404).json({ error: 'Episode not found' });
  const b = req.body || {};
  await run(
    `UPDATE episodes SET season_id = ?, number = ?, name = ?, description = ?, thumbnail_url = ?, duration_sec = ?,
       video_url = ?, hls_url = ?, subtitles = ?, audios = ?, published = ? WHERE id = ?`,
    b.seasonId !== undefined ? num(b.seasonId) : e.season_id,
    b.number !== undefined ? Number(b.number) : e.number,
    b.name ?? e.name,
    b.description ?? e.description,
    b.thumbnailUrl ?? e.thumbnail_url,
    b.durationSec !== undefined ? Number(b.durationSec) : e.duration_sec,
    b.videoUrl ?? e.video_url,
    b.hlsUrl ?? e.hls_url,
    b.subtitles ? JSON.stringify(b.subtitles) : e.subtitles,
    b.audios ? JSON.stringify(b.audios) : e.audios,
    b.published !== undefined ? (b.published ? 1 : 0) : e.published,
    id
  );
  res.json({ message: 'Episode updated' });
}));

router.delete('/episodes/:id', ah(async (req, res) => {
  await run('DELETE FROM episodes WHERE id = ?', Number(req.params.id));
  res.json({ message: 'Episode deleted' });
}));

/* --------------------------------- uploads -------------------------------- */
router.post('/upload', (req, res) => {
  upload.single('file')(req, res, async (err) => {
    try {
      if (err) return res.status(400).json({ error: err.message });
      if (!req.file) return res.status(400).json({ error: 'No file uploaded' });
      const kind = req.query.kind === 'image' ? 'images' : 'videos';
      const url = `/media/${kind}/${req.file.filename}`;
      if (kind === 'images') return res.status(201).json({ url, kind: 'image' });

      const info = await run(
        'INSERT INTO media_assets (filename, original_name, url, status, size_bytes) VALUES (?, ?, ?, ?, ?) RETURNING id',
        req.file.filename,
        req.file.originalname,
        url,
        'UPLOADED',
        req.file.size
      );
      res.status(201).json({ assetId: Number(info.lastInsertRowid), url, kind: 'video', status: 'UPLOADED' });
    } catch (e) {
      console.error('[upload]', e);
      res.status(500).json({ error: 'Upload failed' });
    }
  });
});

router.get('/media', ah(async (_req, res) => {
  const rows = await q(
    'SELECT id, filename, original_name AS originalName, url, hls_url AS hlsUrl, status, renditions, error, size_bytes AS sizeBytes, created_at AS createdAt FROM media_assets ORDER BY id DESC LIMIT 100'
  );
  res.json(rows.map((m) => ({ ...m, renditions: JSON.parse(m.renditions || '[]') })));
}));

router.get('/media/:id', ah(async (req, res) => {
  const m = await one('SELECT * FROM media_assets WHERE id = ?', Number(req.params.id));
  if (!m) return res.status(404).json({ error: 'Media not found' });
  res.json({ ...m, renditions: JSON.parse(m.renditions || '[]') });
}));

router.post('/media/:id/transcode', ah(async (req, res) => {
  const id = Number(req.params.id);
  const asset = await one('SELECT * FROM media_assets WHERE id = ?', id);
  if (!asset) return res.status(404).json({ error: 'Media not found' });
  if (asset.status === 'PROCESSING') return res.status(409).json({ error: 'Already processing' });

  const input = path.join(UPLOAD_DIR, 'videos', asset.filename);
  if (!fs.existsSync(input)) return res.status(404).json({ error: 'Source file missing' });

  const hlsUrl = `/hls/${id}/master.m3u8`;
  await run("UPDATE media_assets SET status = 'PROCESSING', error = NULL WHERE id = ?", id);
  res.status(202).json({ message: 'Transcoding started', assetId: id, hlsUrl });

  transcodeToHls(input, id)
    .then(async ({ renditions }) => {
      await run(
        "UPDATE media_assets SET status = 'READY', hls_url = ?, renditions = ? WHERE id = ?",
        hlsUrl,
        JSON.stringify(renditions),
        id
      );
    })
    .catch(async (err) => {
      try {
        await run(
          "UPDATE media_assets SET status = 'FAILED', error = ? WHERE id = ?",
          String(err.message).slice(0, 500),
          id
        );
      } catch (dbErr) {
        console.error('[transcode] status update failed:', dbErr.message);
      }
    });
}));

router.delete('/media/:id', ah(async (req, res) => {
  const id = Number(req.params.id);
  const asset = await one('SELECT * FROM media_assets WHERE id = ?', id);
  if (asset) {
    fs.rmSync(path.join(UPLOAD_DIR, 'videos', asset.filename), { force: true });
    await run('DELETE FROM media_assets WHERE id = ?', id);
  }
  res.json({ message: 'Media deleted' });
}));

/* ---------------------------------- users --------------------------------- */
router.get('/users', ah(async (req, res) => {
  const term = String(req.query.q || '');
  res.json(
    await q(
      `SELECT id, email, name, role, created_at AS createdAt FROM users
        WHERE email ILIKE ? OR name ILIKE ? ORDER BY created_at DESC LIMIT 200`,
      `%${term}%`,
      `%${term}%`
    )
  );
}));

router.patch('/users/:id/role', ah(async (req, res) => {
  const role = req.body?.role === 'ADMIN' ? 'ADMIN' : 'USER';
  if (Number(req.params.id) === req.user.id) return res.status(400).json({ error: 'You cannot change your own role' });
  await run('UPDATE users SET role = ? WHERE id = ?', role, Number(req.params.id));
  res.json({ message: 'Role updated' });
}));

router.delete('/users/:id', ah(async (req, res) => {
  if (Number(req.params.id) === req.user.id) return res.status(400).json({ error: 'You cannot delete your own account' });
  await run('DELETE FROM users WHERE id = ?', Number(req.params.id));
  res.json({ message: 'User deleted' });
}));

/* --------------------------------- reports -------------------------------- */
router.get('/reports', ah(async (_req, res) => {
  res.json(
    await q(`SELECT r.id, r.reason, r.status, r.created_at AS createdAt, t.title AS titleName, t.id AS titleId,
              u.email AS userEmail
         FROM reports r LEFT JOIN titles t ON t.id = r.title_id LEFT JOIN users u ON u.id = r.user_id
        ORDER BY r.created_at DESC LIMIT 100`)
  );
}));

router.patch('/reports/:id', ah(async (req, res) => {
  const status = ['OPEN', 'REVIEWED', 'DISMISSED'].includes(req.body?.status) ? req.body.status : 'REVIEWED';
  await run('UPDATE reports SET status = ? WHERE id = ?', status, Number(req.params.id));
  res.json({ message: 'Report updated' });
}));

/* --------------------------------- premium -------------------------------- */
const ORDER_STATUSES = ['PENDING', 'CLAIMED', 'PAID', 'REJECTED'];

router.get('/premium/orders', ah(async (req, res) => {
  const status = String(req.query.status || '').toUpperCase();
  const filter = ORDER_STATUSES.includes(status) ? 'WHERE o.status = ?' : '';
  const rows = await q(
    `SELECT o.*, u.email AS user_email FROM premium_orders o JOIN users u ON u.id = o.user_id
      ${filter} ORDER BY o.id DESC LIMIT 200`,
    ...(filter ? [status] : [])
  );
  res.json(rows.map((o) => ({ ...orderView(o), userEmail: o.user_email })));
}));

/** Mark a checked payment as PAID, which turns premium on for that user. */
router.patch('/premium/orders/:id', ah(async (req, res) => {
  const order = await one('SELECT * FROM premium_orders WHERE id = ?', Number(req.params.id));
  if (!order) return res.status(404).json({ error: 'Order not found' });
  const status = String(req.body?.status || '').toUpperCase();
  if (status !== 'PAID' && status !== 'REJECTED') {
    return res.status(400).json({ error: 'Status must be PAID or REJECTED' });
  }
  if (order.status === 'PAID') return res.status(409).json({ error: 'Order is already paid' });

  if (status === 'PAID') {
    return res.json({ message: 'Premium granted', premiumUntil: await grantPremium(order) });
  }
  await run("UPDATE premium_orders SET status = 'REJECTED' WHERE id = ?", order.id);
  res.json({ message: 'Order marked rejected' });
}));

/* ------------------------------ notifications ----------------------------- */
router.post('/notifications', ah(async (req, res) => {
  const title = String(req.body?.title || '').trim();
  if (!title) return res.status(400).json({ error: 'Title required' });
  await run('INSERT INTO notifications (user_id, title, body) VALUES (NULL, ?, ?)', title, req.body?.body || null);
  res.status(201).json({ message: 'Notification sent to all users' });
}));

export default router;
