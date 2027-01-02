#!/usr/bin/env node
/**
 * Keeps a copy of the release key outside the phone, locked with a password that is typed and never stored.
 *   node scripts/backup-key.js                          makes kunci-manify-<date>.bak in the Download folder
 *   node scripts/backup-key.js open <file> <folder>     unlocks one again, on any computer with Node
 * This script holds no secret, which is why it can live in the public repository while the key cannot.
 */
const fs = require('fs'), path = require('path'), crypto = require('crypto'), readline = require('readline');
const MAGIC = Buffer.from('MANIFYKEY1');
const stretch = (word, salt) => crypto.scryptSync(word.normalize('NFC'), salt, 32, { N: 2 ** 16, r: 8, p: 1, maxmem: 256 * 2 ** 20 });

function lock(files, word) {
  const salt = crypto.randomBytes(16), iv = crypto.randomBytes(12), c = crypto.createCipheriv('aes-256-gcm', stretch(word, salt), iv);
  const body = Buffer.concat([c.update(JSON.stringify(files)), c.final()]);
  return Buffer.concat([MAGIC, salt, iv, c.getAuthTag(), body]);
}
function unlock(box, word) {
  if (!box.subarray(0, 10).equals(MAGIC)) throw Error('Ini bukan cadangan kunci Manify.');
  const d = crypto.createDecipheriv('aes-256-gcm', stretch(word, box.subarray(10, 26)), box.subarray(26, 38)); d.setAuthTag(box.subarray(38, 54));
  try { return JSON.parse(Buffer.concat([d.update(box.subarray(54)), d.final()])); } catch { throw Error('Kata sandinya salah, atau berkasnya rusak.'); }
}

const typed = process.stdin.isTTY ? null : fs.readFileSync(0, 'utf8').split('\n');
/** Asks without showing what is typed. */
function ask(text) {
  if (typed) return Promise.resolve(typed.shift() || '');
  return new Promise((done) => {
    const r = readline.createInterface({ input: process.stdin, output: process.stdout, terminal: true });
    r.question(text, (answer) => { r.close(); process.stdout.write('\n'); done(answer); });
    r._writeToOutput = () => {};
  });
}

(async () => {
  const [what, from, to] = process.argv.slice(2);
  if (what === 'open') {
    if (!from || !to) throw Error('Pakai: backup-key.js open <berkas> <folder tujuan>');
    const files = unlock(fs.readFileSync(from), await ask('Kata sandi: '));
    fs.mkdirSync(to, { recursive: true, mode: 0o700 });
    for (const [name, body] of Object.entries(files)) fs.writeFileSync(path.join(to, path.basename(name)), Buffer.from(body, 'base64'), { mode: 0o600, flag: 'wx' });
    return console.log(`Kunci ada di ${to}`);
  }
  const home = process.env.MANIFY_HOME || path.join(process.env.HOME, 'ManifyAnime'), dir = path.join(home, 'signing');
  const files = Object.fromEntries(['manify.p12', 'pass'].map((n) => [n, fs.readFileSync(path.join(dir, n)).toString('base64')]));
  const d = new Date(), day = `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
  const out = path.join(process.env.OUT || path.join(process.env.HOME, 'storage/shared/Download'), `kunci-manify-${day}.bak`);
  const word = await ask('Buat kata sandi, minimal 10 huruf: ');
  if (word.length < 10) throw Error('Kata sandinya terlalu pendek.');
  if ((await ask('Ketik sekali lagi: ')) !== word) throw Error('Kedua kata sandi tidak sama.');
  fs.writeFileSync(out, lock(files, word), { flag: 'wx' });
  // Opened again from the disk, so that the copy is known to work
  if (JSON.stringify(unlock(fs.readFileSync(out), word)) !== JSON.stringify(files)) throw Error('Cadangannya tidak terbaca kembali.');
  console.log(`Jadi dan sudah diuji: ${out}\nPindahkan ke flashdisk atau penyimpanan pribadimu, lalu hapus dari Download.`);
})().catch((e) => { console.error(e.code === 'EEXIST' ? `Sudah ada: ${e.path}` : e.message); process.exit(1); });
