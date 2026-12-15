import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

export const HLS_ROOT = path.resolve(process.env.HLS_DIR || 'storage/hls');
fs.mkdirSync(HLS_ROOT, { recursive: true });

export function ffmpegAvailable() {
  const probe = spawnSync('ffmpeg', ['-version'], { encoding: 'utf8' });
  return probe.status === 0;
}

function sourceHeight(input) {
  const probe = spawnSync('ffprobe', ['-v', 'error', '-select_streams', 'v:0', '-show_entries', 'stream=height', '-of', 'csv=p=0', input], {
    encoding: 'utf8',
  });
  const h = Number((probe.stdout || '').trim());
  return Number.isFinite(h) && h > 0 ? h : 1080;
}

const LADDER = [
  { height: 360, bitrate: 800 },
  { height: 480, bitrate: 1400 },
  { height: 720, bitrate: 2800 },
  { height: 1080, bitrate: 5000 },
];

/**
 * Build an adaptive HLS ladder (360p-1080p) with FFmpeg.
 * Resolves with { hlsPath, renditions }. Rejects with a readable error.
 */
export function transcodeToHls(inputPath, assetId, onProgress = () => {}) {
  return new Promise((resolve, reject) => {
    if (!ffmpegAvailable()) {
      return reject(new Error('FFmpeg is not installed on this server. Install ffmpeg to enable HLS transcoding.'));
    }
    const maxHeight = sourceHeight(inputPath);
    const renditions = LADDER.filter((r) => r.height <= maxHeight + 40);
    if (!renditions.length) renditions.push(LADDER[0]);

    const outDir = path.join(HLS_ROOT, String(assetId));
    fs.rmSync(outDir, { recursive: true, force: true });
    renditions.forEach((_, i) => fs.mkdirSync(path.join(outDir, String(i)), { recursive: true }));

    const scaleFilter = renditions
      .map((r, i) => `[v${i}]scale=-2:${r.height}[vo${i}]`)
      .join(';');
    const filter = `[0:v]split=${renditions.length}${renditions.map((_, i) => `[v${i}]`).join('')};${scaleFilter}`;

    const args = ['-y', '-i', inputPath, '-filter_complex', filter];
    renditions.forEach((r, i) => {
      args.push('-map', `[vo${i}]`);
      args.push('-map', '0:a:0?');
      args.push(`-c:v:${i}`, 'libx264', `-b:v:${i}`, `${r.bitrate}k`, `-maxrate:${i}`, `${Math.round(r.bitrate * 1.3)}k`, `-bufsize:${i}`, `${r.bitrate * 2}k`);
      args.push(`-c:a:${i}`, 'aac', `-b:a:${i}`, '128k');
      args.push(`-ac:${i}`, '2', `-ar:${i}`, '48000');
    });
    args.push(
      '-preset', 'veryfast',
      '-g', '48', '-keyint_min', '48', '-sc_threshold', '0',
      '-f', 'hls',
      '-hls_time', '6',
      '-hls_playlist_type', 'vod',
      '-hls_segment_filename', path.join(outDir, '%v', 'seg_%03d.ts'),
      '-master_pl_name', 'master.m3u8',
      '-var_stream_map', renditions.map((_, i) => `v:${i},a:${i}`).join(' '),
      path.join(outDir, '%v', 'index.m3u8')
    );

    const child = spawn('ffmpeg', args);
    let lastError = '';
    let duration = 0;
    child.stderr.on('data', (buf) => {
      const text = buf.toString();
      const d = text.match(/Duration: (\d+):(\d+):(\d+)/);
      if (d) duration = Number(d[1]) * 3600 + Number(d[2]) * 60 + Number(d[3]);
      const t = text.match(/time=(\d+):(\d+):(\d+)/);
      if (t && duration) {
        const sec = Number(t[1]) * 3600 + Number(t[2]) * 60 + Number(t[3]);
        onProgress(Math.min(99, Math.round((sec / duration) * 100)));
      }
      lastError = text.slice(-800);
    });
    child.on('error', (err) => reject(err));
    child.on('close', (code) => {
      if (code !== 0) return reject(new Error(`FFmpeg failed: ${lastError.trim().split('\n').pop() || 'unknown error'}`));
      const master = path.join(outDir, 'master.m3u8');
      if (!fs.existsSync(master)) return reject(new Error('FFmpeg finished but master.m3u8 is missing'));
      resolve({
        hlsPath: outDir,
        renditions: renditions.map((r) => `${r.height}p`),
      });
    });
  });
}
