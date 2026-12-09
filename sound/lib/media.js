// MP4 (from Sticker Studio) -> sticker WebP + Ogg/Opus, using only ffmpeg.
import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { buildWhatsAppStickerMeta, injectWhatsAppExif, parseWebpInfo } from './webp.js';

const LIMIT = 950_000;

export async function createSoundSticker({ filePath }) {
  if (!filePath || !existsSync(filePath)) throw new Error(`File ledu: ${filePath}`);
  const dir = mkdtempSync(path.join(tmpdir(), 'snd-'));
  const ff = args => execFileSync('ffmpeg', ['-y', '-hide_banner', '-loglevel', 'error', ...args], { stdio: 'pipe' });
  try {
    const duration = Number(execFileSync('ffprobe', ['-v', 'error', '-show_entries', 'format=duration',
      '-of', 'default=nw=1:nk=1', filePath]).toString().trim()) || 5;
    const seconds = Math.min(10, duration);

    const ogg = path.join(dir, 'a.ogg');
    try {
      ff(['-i', filePath, '-t', String(seconds), '-vn', '-ac', '1', '-ar', '48000', '-c:a', 'libopus', '-b:a', '64k', ogg]);
    } catch {
      throw new Error('Ee video lo sound ledu. App lo sound unna MP4 save cheyandi.');
    }
    const audioBuffer = readFileSync(ogg);
    const soundSha256 = createHash('sha256').update(audioBuffer).digest('base64');
    const meta = buildWhatsAppStickerMeta({ packName: 'Sticker Studio', publisher: 'Nikhil', emojis: ['🔊'], soundSha256 });

    const webp = path.join(dir, 's.webp');
    for (const [fps, q] of [[15, 70], [12, 55], [10, 40], [8, 25], [6, 10]]) {
      ff(['-i', filePath, '-t', String(seconds), '-an', '-vf',
        `fps=${fps},scale=512:512:force_original_aspect_ratio=decrease,pad=512:512:(ow-iw)/2:(oh-ih)/2:color=0x00000000,format=rgba`,
        '-c:v', 'libwebp_anim', '-loop', '0', '-q:v', String(q), webp]);
      const webpBuffer = injectWhatsAppExif(readFileSync(webp), meta, { forceAnimatedDurationMs: Math.round(seconds * 1000) });
      if (webpBuffer.length <= LIMIT) {
        const info = parseWebpInfo(webpBuffer);
        return {
          webpBuffer, width: info.width, height: info.height, isAnimated: info.isAnimated,
          emojis: ['🔊'], exifMeta: meta, soundSha256,
          audioBuffer, audioSeconds: Math.max(1, Math.round(seconds)), audioMimetype: 'audio/ogg; codecs=opus',
        };
      }
    }
    throw new Error('Sticker size ekkuva. Video trim taggiyandi.');
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}
