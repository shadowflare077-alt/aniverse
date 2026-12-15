import { Router } from 'express';
import { one, q, run } from '../db.js';
import { mapTitle, TITLE_SELECT, getTitleDetail } from '../catalog-helpers.js';

const router = Router();

const published = (extra = '', ...params) =>
  q(`${TITLE_SELECT} WHERE t.status = 'PUBLISHED' ${extra}`, ...params).map(mapTitle);

router.get('/home', (req, res) => {
  const genres = q('SELECT * FROM genres ORDER BY name');
  const sections = {
    featured: published('AND t.featured = 1 ORDER BY t.created_at DESC LIMIT 6'),
    trending: published('ORDER BY t.views DESC, t.rating DESC LIMIT 12'),
    recentlyAdded: published('ORDER BY t.created_at DESC LIMIT 12'),
    popularMovies: published("AND t.type = 'MOVIE' ORDER BY t.views DESC LIMIT 12"),
    anime: published("AND t.type = 'ANIME' ORDER BY t.rating DESC LIMIT 12"),
    genres,
    continueWatching: [],
    recommended: [],
  };

  if (req.user) {
    sections.continueWatching = q(
      `SELECT e.id AS episode_id, e.name AS episode_name, e.number AS episode_number,
              e.season_id, e.thumbnail_url, h.position_sec, h.duration_sec, h.updated_at, t.id AS title_id
         FROM history h
         JOIN episodes e ON e.id = h.episode_id
         JOIN titles t ON t.id = e.title_id
        WHERE h.user_id = ? AND h.profile_id = ? AND t.status = 'PUBLISHED'
          -- One row per title: the newest history row for that title.
          AND h.id = (
            SELECT h2.id FROM history h2
              JOIN episodes e2 ON e2.id = h2.episode_id
             WHERE h2.user_id = h.user_id AND h2.profile_id = h.profile_id
               AND e2.title_id = t.id
             ORDER BY h2.updated_at DESC, h2.id DESC LIMIT 1)
        ORDER BY h.updated_at DESC LIMIT 12`,
      req.user.id,
      req.profileId
    ).map((row) => {
      const t = mapTitle(one(`${TITLE_SELECT} WHERE t.id = ?`, row.title_id));
      return {
        ...t,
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
      };
    });

    const favouriteGenres = q(
      `SELECT tg.genre_id FROM title_genres tg
        WHERE tg.title_id IN (
          SELECT e.title_id FROM history h JOIN episodes e ON e.id = h.episode_id
           WHERE h.user_id = ? AND h.profile_id = ?
          UNION
          SELECT title_id FROM ratings WHERE user_id = ? AND score >= 7
        )
        GROUP BY tg.genre_id ORDER BY COUNT(*) DESC LIMIT 4`,
      req.user.id,
      req.profileId,
      req.user.id
    ).map((r) => r.genre_id);

    if (favouriteGenres.length) {
      const placeholders = favouriteGenres.map(() => '?').join(',');
      sections.recommended = published(
        `AND t.id IN (SELECT title_id FROM title_genres WHERE genre_id IN (${placeholders}))
         AND t.id NOT IN (SELECT e.title_id FROM history h JOIN episodes e ON e.id = h.episode_id
                           WHERE h.user_id = ? AND h.profile_id = ?)
         ORDER BY t.views DESC LIMIT 12`,
        ...favouriteGenres,
        req.user.id,
        req.profileId
      );
    }
    if (!sections.recommended.length) {
      sections.recommended = sections.trending.slice(0, 8);
    }
  }

  res.json(sections);
});

router.get('/genres', (_req, res) => res.json(q('SELECT * FROM genres ORDER BY name')));

router.get('/titles', (req, res) => {
  const { q: term, genre, language, year, type, sort = 'popular', page = '1', limit = '20' } = req.query;
  const where = ["t.status = 'PUBLISHED'"];
  const params = [];

  if (term) {
    where.push('(t.title LIKE ? OR t.description LIKE ?)');
    params.push(`%${term}%`, `%${term}%`);
  }
  if (genre) {
    where.push('t.id IN (SELECT tg.title_id FROM title_genres tg JOIN genres g ON g.id = tg.genre_id WHERE g.name = ?)');
    params.push(genre);
  }
  if (language) {
    where.push('LOWER(t.language) = LOWER(?)');
    params.push(language);
  }
  if (year) {
    where.push('t.year = ?');
    params.push(Number(year));
  }
  if (type) {
    where.push('t.type = ?');
    params.push(String(type).toUpperCase());
  }

  const orderBy =
    sort === 'latest'
      ? 't.created_at DESC, t.year DESC'
      : sort === 'rating'
        ? 't.rating DESC, t.views DESC'
        : 't.views DESC, t.rating DESC';

  const pageNum = Math.max(1, Number(page) || 1);
  const pageSize = Math.min(50, Math.max(1, Number(limit) || 20));
  const offset = (pageNum - 1) * pageSize;

  const total = one(
    `SELECT COUNT(*) AS c FROM titles t WHERE ${where.join(' AND ')}`,
    ...params
  ).c;
  const items = q(
    `${TITLE_SELECT} WHERE ${where.join(' AND ')} ORDER BY ${orderBy} LIMIT ? OFFSET ?`,
    ...params,
    pageSize,
    offset
  ).map(mapTitle);

  res.json({ total, page: pageNum, pageSize, items });
});

router.get('/search/suggest', (req, res) => {
  const term = String(req.query.q || '').trim();
  if (!term) return res.json({ titles: [], genres: [] });
  res.json({
    titles: q(
      `${TITLE_SELECT} WHERE t.status = 'PUBLISHED' AND t.title LIKE ? ORDER BY t.views DESC LIMIT 8`,
      `%${term}%`
    ).map((r) => ({ id: r.id, title: r.title, posterUrl: r.poster_url, year: r.year })),
    genres: q('SELECT name FROM genres WHERE name LIKE ? LIMIT 5', `%${term}%`),
  });
});

router.get('/titles/:id', (req, res) => {
  const detail = getTitleDetail(Number(req.params.id));
  if (!detail) return res.status(404).json({ error: 'Title not found' });
  if (detail.status !== 'PUBLISHED' && req.user?.role !== 'ADMIN') {
    return res.status(404).json({ error: 'Title not found' });
  }
  const similar = q(
    `${TITLE_SELECT} WHERE t.status = 'PUBLISHED' AND t.id != ?
      AND t.id IN (SELECT tg.title_id FROM title_genres tg
                    WHERE tg.genre_id IN (SELECT genre_id FROM title_genres WHERE title_id = ?))
     ORDER BY t.views DESC LIMIT 8`,
    detail.id,
    detail.id
  ).map(mapTitle);
  res.json({ ...detail, similar });
});

router.post('/titles/:id/view', (req, res) => {
  run('UPDATE titles SET views = views + 1 WHERE id = ?', Number(req.params.id));
  res.json({ message: 'ok' });
});

export default router;
