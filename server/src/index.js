import 'dotenv/config';
import express from 'express';
import cors from 'cors';
import path from 'node:path';
import { attachProfile, attachUser, rateLimit } from './auth.js';
import authRoutes from './routes/auth.js';
import catalogRoutes from './routes/catalog.js';
import libraryRoutes from './routes/library.js';
import adminRoutes, { UPLOAD_DIR } from './routes/admin.js';
import premiumRoutes from './routes/premium.js';
import supportRoutes from './routes/support.js';
import { HLS_ROOT, ffmpegAvailable } from './media.js';
import { ensureSeed } from './seed.js';
import { one } from './db.js';

const app = express();
const PORT = Number(process.env.PORT) || 4000;
const root = path.resolve(import.meta.dirname, '..');

app.set('trust proxy', 1);
app.use(cors());
app.use(express.json({ limit: '2mb' }));
app.use(express.urlencoded({ extended: true }));
app.use('/api', rateLimit({ windowMs: 60_000, max: 600 }));
app.use(attachUser);
app.use(attachProfile);

app.use('/api/auth', authRoutes);
app.use('/api/catalog', catalogRoutes);
app.use('/api/library', libraryRoutes);
app.use('/api/admin', adminRoutes);
app.use('/api/premium', premiumRoutes);
app.use('/api/support', supportRoutes);

app.get('/api/health', async (_req, res) => {
  try {
    await one('SELECT 1 AS ok');
    res.json({ status: 'ok', database: 'up', ffmpeg: ffmpegAvailable(), time: new Date().toISOString() });
  } catch (err) {
    res.status(503).json({ status: 'error', database: 'down', error: err.message });
  }
});

// Public media. HLS playlists and uploads are served with HTTP range support by express.static.
app.use('/images', express.static(path.join(root, 'public/images'), { maxAge: '7d' }));
app.use('/media', express.static(UPLOAD_DIR, { maxAge: '1d', acceptRanges: true }));
app.use('/hls', express.static(HLS_ROOT, { acceptRanges: true }));

// Admin dashboard and web player (static SPAs)
app.use('/admin', express.static(path.join(root, 'public/admin')));
app.use('/app', express.static(path.join(root, 'public/app')));
app.get('/', (_req, res) => res.redirect('/app/'));

app.use('/api', (_req, res) => res.status(404).json({ error: 'Endpoint not found' }));

// Central error handler
app.use((err, _req, res, _next) => {
  console.error('[error]', err);
  const status = err.status || 500;
  res.status(status).json({ error: status === 500 ? 'Internal server error' : err.message });
});

if (process.env.SKIP_SEED !== 'true') {
  try {
    await ensureSeed();
  } catch (err) {
    console.error('[seed] failed:', err);
    process.exit(1);
  }
}

const server = app.listen(PORT, '0.0.0.0', () => {
  console.log(`AniVerse API running on http://localhost:${PORT}`);
  console.log(`Admin dashboard: http://localhost:${PORT}/admin/`);
  console.log(`FFmpeg: ${ffmpegAvailable() ? 'available (HLS transcoding on)' : 'not installed (progressive MP4 only)'}`);
});

export { app, server };
