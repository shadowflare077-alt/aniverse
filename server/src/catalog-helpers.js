import { q, one } from './db.js';

const GENRE_LIST_SQL = `(SELECT string_agg(g.name, ',') FROM title_genres tg
  JOIN genres g ON g.id = tg.genre_id WHERE tg.title_id = t.id) AS genre_names`;

const EPISODE_COUNT_SQL = `(SELECT COUNT(*) FROM episodes e WHERE e.title_id = t.id AND e.published = 1) AS episode_count`;

export const TITLE_SELECT = `SELECT t.*, ${GENRE_LIST_SQL}, ${EPISODE_COUNT_SQL} FROM titles t`;

export function mapTitle(row) {
  if (!row) return null;
  return {
    id: row.id,
    type: row.type,
    title: row.title,
    description: row.description,
    posterUrl: row.poster_url,
    bannerUrl: row.banner_url,
    year: row.year,
    language: row.language,
    rating: row.rating,
    ageRating: row.age_rating,
    status: row.status,
    featured: !!row.featured,
    views: row.views,
    genres: row.genre_names ? row.genre_names.split(',') : [],
    episodeCount: row.episode_count ?? 0,
    createdAt: row.created_at,
  };
}

export function mapEpisode(row) {
  if (!row) return null;
  return {
    id: row.id,
    titleId: row.title_id,
    seasonId: row.season_id,
    seasonNumber: row.season_number ?? null,
    number: row.number,
    name: row.name,
    description: row.description,
    thumbnailUrl: row.thumbnail_url,
    durationSec: row.duration_sec,
    videoUrl: row.video_url,
    hlsUrl: row.hls_url,
    subtitles: JSON.parse(row.subtitles || '[]'),
    audios: JSON.parse(row.audios || '[]'),
    views: row.views,
    published: !!row.published,
  };
}

export async function getTitleDetail(id) {
  const row = await one(`${TITLE_SELECT} WHERE t.id = ?`, id);
  if (!row) return null;
  const title = mapTitle(row);
  const seasons = await q('SELECT * FROM seasons WHERE title_id = ? ORDER BY number', id);
  const episodes = (
    await q(
      `SELECT e.*, s.number AS season_number FROM episodes e
       LEFT JOIN seasons s ON s.id = e.season_id
       WHERE e.title_id = ? ORDER BY COALESCE(s.number, 0), e.number`,
      id
    )
  ).map(mapEpisode);
  const ratings = await one('SELECT COUNT(*) AS c, AVG(score) AS avg FROM ratings WHERE title_id = ?', id);
  return {
    ...title,
    seasons: seasons.map((s) => ({
      id: s.id,
      number: s.number,
      name: s.name,
      episodes: episodes.filter((e) => e.seasonId === s.id),
    })),
    episodes: episodes.filter((e) => !e.seasonId),
    ratingCount: ratings?.c || 0,
    userRating: ratings?.avg ? Math.round(ratings.avg * 10) / 10 : null,
  };
}

export async function isPublished(id) {
  const row = await one('SELECT status FROM titles WHERE id = ?', id);
  return row?.status === 'PUBLISHED';
}
