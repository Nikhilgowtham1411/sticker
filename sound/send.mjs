// Usage: node send.mjs <receiver number with country code> [video.mp4]
// Unofficial WhatsApp client: the sending number can get banned.
import { readdirSync, statSync, existsSync, rmSync } from 'node:fs';
import { createInterface } from 'node:readline/promises';
import { homedir } from 'node:os';
import path from 'node:path';
import * as baileys from '@whiskeysockets/baileys';
import pino from 'pino';
import { sendSoundSticker } from './lib/sender.js';
import { createSoundSticker } from './lib/media.js';

const { default: makeWASocket, useMultiFileAuthState, DisconnectReason, Browsers, fetchLatestWaWebVersion } = baileys;
const here = path.dirname(new URL(import.meta.url).pathname);
const authDir = path.join(here, 'auth');
const sleep = ms => new Promise(r => setTimeout(r, ms));

const to = (process.argv[2] || '').replace(/\D/g, '');
if (to.length < 11) {
  console.log('Usage: node send.mjs 91XXXXXXXXXX [video.mp4]');
  process.exit(1);
}

function latestMp4() {
  const dir = path.join(homedir(), 'storage/movies/StickerStudio');
  if (!existsSync(dir)) return null;
  return readdirSync(dir).filter(f => f.endsWith('.mp4')).map(f => path.join(dir, f))
    .sort((a, b) => statSync(b).mtimeMs - statSync(a).mtimeMs)[0] || null;
}

const file = process.argv[3] || latestMp4();
if (!file) {
  console.log('MP4 dorakaledu. App lo "MP4 save" cheyandi, termux-setup-storage run cheyandi.');
  process.exit(1);
}
console.log('Sticker tayaru avutundi:', path.basename(file));
const media = await createSoundSticker({ filePath: file });

async function connect(attempt = 0) {
  const { state, saveCreds } = await useMultiFileAuthState(authDir);
  let version;
  try { version = (await fetchLatestWaWebVersion({})).version; } catch {}
  const sock = makeWASocket({
    auth: state, logger: pino({ level: 'silent' }), browser: Browsers.ubuntu('Chrome'),
    ...(version ? { version } : {}),
  });
  sock.ev.on('creds.update', saveCreds);

  let from;
  if (!state.creds.registered) {
    const rl = createInterface({ input: process.stdin, output: process.stdout });
    from = (await rl.question('Pampe number (91XXXXXXXXXX): ')).replace(/\D/g, '');
    rl.close();
  }

  return new Promise((resolve, reject) => {
    let asked = false;
    sock.ev.on('connection.update', async ({ connection, lastDisconnect, qr }) => {
      if (qr && from && !asked) {
        asked = true;
        const code = await sock.requestPairingCode(from);
        console.log(`\nPairing code: ${code}\nWhatsApp > Linked devices > Link a device > Link with phone number\n`);
      }
      if (connection === 'open') resolve(sock);
      if (connection === 'close') {
        const status = lastDisconnect?.error?.output?.statusCode;
        if (status === DisconnectReason.loggedOut) {
          rmSync(authDir, { recursive: true, force: true });
          reject(new Error('Logout ayindi. Malli run cheyandi.'));
        } else if (attempt < 5) {
          sleep(2000).then(() => connect(attempt + 1)).then(resolve, reject);
        } else {
          reject(lastDisconnect?.error || new Error('Connect avvaledu'));
        }
      }
    });
  });
}

try {
  const sock = await connect();
  await sleep(3000);
  await sendSoundSticker(sock, `${to}@s.whatsapp.net`, { ...media, baileys });
  await sleep(5000);
  console.log('Pampanu ✅  WhatsApp lo sticker tap chesi sound check cheyandi.');
  process.exit(0);
} catch (e) {
  console.log('Error:', e.message);
  process.exit(1);
}
