import bcrypt from 'bcryptjs';
import { one, run, pool } from './db.js';

/* Demo content uses one free sample clip (Big Buck Bunny, Blender Foundation, CC BY)
   served from this server so playback works offline. Add your own licensed
   uploads from the admin dashboard. */
const SAMPLE_VIDEOS = ['/media/videos/demo.mp4'];
const SAMPLE_HLS = null;

const GENRES = [
  'Action', 'Adventure', 'Comedy', 'Drama', 'Fantasy', 'Horror', 'Isekai',
  'Mecha', 'Mystery', 'Romance', 'Sci-Fi', 'Shounen', 'Slice of Life', 'Thriller',
];

const TITLES = [
  {
    type: 'ANIME', title: 'Neon Blade: Last Ronin', year: 2024, language: 'Japanese', rating: 9.1,
    ageRating: '16+', poster: '/images/poster-1.jpg', banner: '/images/banner-1.jpg', featured: true,
    genres: ['Action', 'Sci-Fi', 'Shounen'],
    description:
      'In a rain-soaked megacity, a disgraced swordsman hunts the syndicate that erased his clan. Every duel costs him a memory.',
    seasons: [
      { number: 1, episodes: 4 },
      { number: 2, episodes: 3 },
    ],
    hls: true,
  },
  {
    type: 'ANIME', title: 'Sky Pirates of Aether', year: 2023, language: 'Japanese', rating: 8.6,
    ageRating: '13+', poster: '/images/poster-2.jpg', banner: '/images/banner-2.jpg', featured: true,
    genres: ['Adventure', 'Fantasy', 'Comedy'],
    description:
      'A girl with a stolen airship and a crew of misfits chase a legend above the clouds, one impossible heist at a time.',
    seasons: [{ number: 1, episodes: 5 }],
  },
  {
    type: 'ANIME', title: 'Spiritwood', year: 2025, language: 'Japanese', rating: 8.9,
    ageRating: '7+', poster: '/images/poster-3.jpg', banner: '/images/banner-1.jpg', featured: false,
    genres: ['Fantasy', 'Mystery', 'Slice of Life'],
    description:
      'A young forest warden learns the language of the old trees, and the debt the village owes them.',
    seasons: [{ number: 1, episodes: 4 }],
  },
  {
    type: 'ANIME', title: 'Titan Protocol Zero', year: 2022, language: 'Japanese', rating: 8.3,
    ageRating: '16+', poster: '/images/poster-4.jpg', banner: '/images/banner-2.jpg', featured: true,
    genres: ['Mecha', 'Action', 'Drama'],
    description:
      'The last mecha pilot of a fallen city must choose between the machine that keeps her alive and the people it protects.',
    seasons: [{ number: 1, episodes: 5 }],
  },
  {
    type: 'MOVIE', title: 'Neon Blade: The Movie', year: 2024, language: 'Japanese', rating: 8.8,
    ageRating: '16+', poster: '/images/poster-1.jpg', banner: '/images/banner-1.jpg', featured: false,
    genres: ['Action', 'Sci-Fi'],
    description:
      'The feature-length cut of the first arc. A full night in the city that never forgives.',
    seasons: [],
  },
  {
    type: 'MOVIE', title: 'Aether: The Cloud Sea', year: 2023, language: 'Japanese', rating: 8.1,
    ageRating: '7+', poster: '/images/poster-2.jpg', banner: '/images/banner-2.jpg', featured: false,
    genres: ['Adventure', 'Fantasy'],
    description: 'A standalone film about the first ship to cross the Cloud Sea and the crew that never came back.',
    seasons: [],
  },
];

export async function ensureSeed() {
  const adminEmail = (process.env.ADMIN_EMAIL || 'admin@aniverse.app').toLowerCase();
  const adminPassword = process.env.ADMIN_PASSWORD || 'Admin@12345';

  // genres
  for (const g of GENRES) {
    if (!(await one('SELECT id FROM genres WHERE name = ?', g))) {
      await run('INSERT INTO genres (name) VALUES (?)', g);
    }
  }

  if (!(await one('SELECT id FROM users WHERE email = ?', adminEmail))) {
    await run(
      'INSERT INTO users (email, password_hash, name, role) VALUES (?, ?, ?, ?)',
      adminEmail,
      await bcrypt.hash(adminPassword, 10),
      'AniVerse Admin',
      'ADMIN'
    );
    const admin = await one('SELECT * FROM users WHERE email = ?', adminEmail);
    await run('INSERT INTO profiles (user_id, name, is_default) VALUES (?, ?, 1)', admin.id, 'Admin');
    console.log(`[seed] admin created: ${adminEmail}`);
  }

  if ((await one('SELECT COUNT(*) AS c FROM titles')).c > 0) return;

  let videoIndex = 0;
  for (const t of TITLES) {
    const info = await run(
      `INSERT INTO titles (type, title, description, poster_url, banner_url, year, language, rating, age_rating, status, featured, views)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?) RETURNING id`,
      t.type,
      t.title,
      t.description,
      t.poster,
      t.banner,
      t.year,
      t.language,
      t.rating,
      t.ageRating,
      t.featured ? 1 : 0,
      Math.floor(Math.random() * 9000) + 800
    );
    const titleId = Number(info.lastInsertRowid);
    for (const name of t.genres) {
      const g = await one('SELECT id FROM genres WHERE name = ?', name);
      if (g) {
        await run(
          'INSERT INTO title_genres (title_id, genre_id) VALUES (?, ?) ON CONFLICT DO NOTHING',
          titleId,
          g.id
        );
      }
    }

    let createdEpisodes = 0;
    let epNumber = 0;
    for (const season of t.seasons) {
      const s = await run(
        'INSERT INTO seasons (title_id, number, name) VALUES (?, ?, ?) RETURNING id',
        titleId,
        season.number,
        `Season ${season.number}`
      );
      const seasonId = Number(s.lastInsertRowid);
      for (let i = 1; i <= season.episodes; i += 1) {
        epNumber += 1;
        createdEpisodes += 1;
        await run(
          `INSERT INTO episodes (title_id, season_id, number, name, description, thumbnail_url, duration_sec,
             video_url, hls_url, subtitles, audios, published)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)`,
          titleId,
          seasonId,
          i,
          `Episode ${i}`,
          `Season ${season.number}, episode ${i} of ${t.title}.`,
          t.banner,
          600 + i * 60,
          SAMPLE_VIDEOS[videoIndex++ % SAMPLE_VIDEOS.length],
          t.hls && i === 1 ? SAMPLE_HLS : null,
          JSON.stringify([
            { lang: 'en', label: 'English', url: 'https://raw.githubusercontent.com/mozilla/vtt.js/master/tests/subtitles/subtitles.vtt' },
          ]),
          JSON.stringify([
            { lang: 'ja', label: 'Japanese' },
            { lang: 'en', label: 'English Dub' },
          ])
        );
      }
    }
    if (createdEpisodes === 0) {
      await run(
        `INSERT INTO episodes (title_id, season_id, number, name, description, thumbnail_url, duration_sec,
           video_url, hls_url, subtitles, audios, published)
         VALUES (?, NULL, 1, ?, ?, ?, ?, ?, NULL, '[]', ?, 1)`,
        titleId,
        'Full Movie',
        t.description,
        t.banner,
        6300,
        SAMPLE_VIDEOS[videoIndex++ % SAMPLE_VIDEOS.length],
        JSON.stringify([{ lang: 'ja', label: 'Japanese' }])
      );
    }
  }

  await run(
    'INSERT INTO notifications (user_id, title, body) VALUES (NULL, ?, ?)',
    'New season added',
    'Season 2 of Neon Blade: Last Ronin is live.'
  );
  console.log('[seed] demo catalog created');
}

// Allow `npm run seed`
if (import.meta.url === `file://${process.argv[1]}`) {
  ensureSeed()
    .then(async () => {
      console.log('Seed complete');
      await pool.end();
    })
    .catch(async (err) => {
      console.error('Seed failed:', err);
      await pool.end();
      process.exit(1);
    });
}
