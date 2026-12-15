import { Router } from 'express';
import { one, q, run } from '../db.js';
import { ah } from '../async-handler.js';
import { attachProfile, requireAuth } from '../auth.js';
import { mapTitle, TITLE_SELECT, getTitleDetail } from '../catalog-helpers.js';

const router = Router();
router.use(requireAuth, attachProfile);

router.get('/watchlist', ah(async (req, res) => {
  const rows = await q(
    `${TITLE_SELECT} JOIN watchlist w ON w.title_id = t.id
      WHERE w.user_id = ? AND w.profile_id = ? ORDER BY w.created_at DESC`,
    req.user.id,
    req.profileId
  );
  res.json(rows.map(mapTitle));
}));

router.post('/watchlist', ah(async (req, res) => {
  const titleId = Number(req.body?.titleId);
  if (!(await one('SELECT id FROM titles WHERE id = ?', titleId))) {
    return res.status(404).json({ error: 'Title not found' });
  }
  await run(
    'INSERT INTO watchlist (user_id, profile_id, title_id) VALUES (?, ?, ?) ON CONFLICT DO NOTHING',
    req.user.id,
    req.profileId,
    titleId
  );
  res.status(201).json({ message: 'Added to watchlist' });
}));

router.delete('/watchlist/:titleId', ah(async (req, res) => {
  await run(
    'DELETE FROM watchlist WHERE user_id = ? AND profile_id = ? AND title_id = ?',
    req.user.id,
    req.profileId,
    Number(req.params.titleId)
  );
  res.json({ message: 'Removed from watchlist' });
}));

router.get('/history', ah(async (req, res) => {
  const rows = await q(
    `SELECT e.id AS episode_id, e.name AS episode_name, e.number AS episode_number,
            e.thumbnail_url, h.position_sec, h.duration_sec, h.updated_at, t.id AS title_id
       FROM history h JOIN episodes e ON e.id = h.episode_id JOIN titles t ON t.id = e.title_id
      WHERE h.user_id = ? AND h.profile_id = ?
        -- One row per title: the newest history row for that title.
        AND h.id = (
          SELECT h2.id FROM history h2
            JOIN episodes e2 ON e2.id = h2.episode_id
           WHERE h2.user_id = h.user_id AND h2.profile_id = h.profile_id
             AND e2.title_id = t.id
           ORDER BY h2.updated_at DESC, h2.id DESC LIMIT 1)
      ORDER BY h.updated_at DESC LIMIT 50`,
    req.user.id,
    req.profileId
  );
  const items = await Promise.all(
    rows.map(async (row) => ({
      ...mapTitle(await one(`${TITLE_SELECT} WHERE t.id = ?`, row.title_id)),
      progress: {
        episodeId: row.episode_id,
        episodeName: row.episode_name,
        episodeNumber: row.episode_number,
        thumbnailUrl: row.thumbnail_url,
        positionSec: row.position_sec,
        durationSec: row.duration_sec,
        percent: row.duration_sec ? Math.min(100, Math.round((row.position_sec / row.duration_sec) * 100)) : 0,
        updatedAt: row.updated_at,
      },
    }))
  );
  res.json(items);
}));

router.delete('/history', ah(async (req, res) => {
  await run('DELETE FROM history WHERE user_id = ? AND profile_id = ?', req.user.id, req.profileId);
  res.json({ message: 'History cleared' });
}));

/** Save playback progress (called periodically by the player). */
router.post('/progress', ah(async (req, res) => {
  const episodeId = Number(req.body?.episodeId);
  const positionSec = Math.max(0, Number(req.body?.positionSec) || 0);
  const durationSec = Math.max(0, Number(req.body?.durationSec) || 0);
  if (!(await one('SELECT id FROM episodes WHERE id = ?', episodeId))) {
    return res.status(404).json({ error: 'Episode not found' });
  }
  await run(
    `INSERT INTO history (user_id, profile_id, episode_id, position_sec, duration_sec, updated_at)
     VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
     ON CONFLICT(user_id, profile_id, episode_id)
     DO UPDATE SET position_sec = excluded.position_sec, duration_sec = excluded.duration_sec,
                   updated_at = CURRENT_TIMESTAMP`,
    req.user.id,
    req.profileId,
    episodeId,
    positionSec,
    durationSec
  );
  res.json({ message: 'Progress saved' });
}));

/** Open the player: bump views and return resume position + sources. */
router.get('/play/:episodeId', ah(async (req, res) => {
  const episodeId = Number(req.params.episodeId);
  const episode = await one(
    `SELECT e.*, s.number AS season_number, t.title AS title_name, t.id AS title_id
       FROM episodes e LEFT JOIN seasons s ON s.id = e.season_id JOIN titles t ON t.id = e.title_id
      WHERE e.id = ?`,
    episodeId
  );
  if (!episode) return res.status(404).json({ error: 'Episode not found' });

  await run('UPDATE episodes SET views = views + 1 WHERE id = ?', episodeId);
  await run('UPDATE titles SET views = views + 1 WHERE id = ?', episode.title_id);

  const history = await one(
    'SELECT position_sec, duration_sec FROM history WHERE user_id = ? AND profile_id = ? AND episode_id = ?',
    req.user.id,
    req.profileId,
    episodeId
  );
  const next = await one(
    `SELECT e.id, e.name, e.number FROM episodes e LEFT JOIN seasons s ON s.id = e.season_id
      WHERE e.title_id = ? AND e.published = 1 AND (COALESCE(s.number,0) > COALESCE((SELECT number FROM seasons WHERE id = ?),0)
        OR (COALESCE(s.number,0) = COALESCE((SELECT number FROM seasons WHERE id = ?),0) AND e.number > ?))
      ORDER BY COALESCE(s.number,0), e.number LIMIT 1`,
    episode.title_id,
    episode.season_id,
    episode.season_id,
    episode.number
  );

  res.json({
    titleId: episode.title_id,
    titleName: episode.title_name,
    episodeId: episode.id,
    episodeName: episode.name,
    episodeNumber: episode.number,
    seasonNumber: episode.season_number,
    videoUrl: episode.video_url,
    hlsUrl: episode.hls_url,
    durationSec: episode.duration_sec,
    subtitles: JSON.parse(episode.subtitles || '[]'),
    audios: JSON.parse(episode.audios || '[]'),
    resumeAtSec: history ? Math.min(history.position_sec, Math.max(0, (history.duration_sec || 0) - 10)) : 0,
    nextEpisode: next ? { id: next.id, name: next.name, number: next.number } : null,
    autoplay: true,
  });
}));

router.post('/ratings', ah(async (req, res) => {
  const titleId = Number(req.body?.titleId);
  const score = Number(req.body?.score);
  if (!(score >= 1 && score <= 10)) return res.status(400).json({ error: 'Score must be 1..10' });
  if (!(await one('SELECT id FROM titles WHERE id = ?', titleId))) {
    return res.status(404).json({ error: 'Title not found' });
  }
  await run(
    `INSERT INTO ratings (user_id, title_id, score) VALUES (?, ?, ?)
     ON CONFLICT(user_id, title_id) DO UPDATE SET score = excluded.score`,
    req.user.id,
    titleId,
    score
  );
  const avg = await one('SELECT AVG(score) AS a, COUNT(*) AS c FROM ratings WHERE title_id = ?', titleId);
  res.json({ message: 'Rating saved', average: Math.round(avg.a * 10) / 10, count: avg.c });
}));

router.get('/ratings', ah(async (req, res) => {
  res.json(await q('SELECT title_id AS titleId, score FROM ratings WHERE user_id = ?', req.user.id));
}));

router.post('/reports', ah(async (req, res) => {
  const titleId = Number(req.body?.titleId);
  const reason = String(req.body?.reason || '').trim();
  if (!reason) return res.status(400).json({ error: 'Reason required' });
  await run(
    'INSERT INTO reports (user_id, title_id, reason) VALUES (?, ?, ?)',
    req.user.id,
    titleId || null,
    reason.slice(0, 500)
  );
  res.status(201).json({ message: 'Report submitted. Our team will review it.' });
}));

router.get('/notifications', ah(async (req, res) => {
  res.json(
    await q(
      `SELECT id, title, body, read, created_at AS createdAt FROM notifications
        WHERE user_id = ? OR user_id IS NULL ORDER BY created_at DESC LIMIT 50`,
      req.user.id
    )
  );
}));

router.post('/notifications/read', ah(async (req, res) => {
  await run('UPDATE notifications SET read = 1 WHERE user_id = ? AND read = 0', req.user.id);
  res.json({ message: 'All notifications marked read' });
}));

router.get('/details/:id', ah(async (req, res) => {
  const detail = await getTitleDetail(Number(req.params.id));
  if (!detail) return res.status(404).json({ error: 'Title not found' });
  res.json(detail);
}));

export default router;
