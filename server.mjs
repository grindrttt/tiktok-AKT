import { createServer } from 'node:http';
import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { makeClip } from './public/clips.mjs';

const port = Number(process.env.AKT_PORT || 4178);
const address = `127.0.0.1:${port}`;
const dataFile = resolve(process.env.AKT_DATA || fileURLToPath(new URL('./data/clips.json', import.meta.url)));
const assets = new Map([
  ['/', ['index.html', 'text/html; charset=utf-8']],
  ['/index.html', ['index.html', 'text/html; charset=utf-8']],
  ['/akt.png', ['akt.png', 'image/png']],
  ['/style.css', ['style.css', 'text/css; charset=utf-8']],
  ['/app.js', ['app.js', 'text/javascript; charset=utf-8']],
  ['/glyph.js', ['glyph.js', 'text/javascript; charset=utf-8']],
  ['/clips.mjs', ['clips.mjs', 'text/javascript; charset=utf-8']],
]);

function send(response, status, value) {
  response.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  response.end(JSON.stringify(value));
}

const load = () => existsSync(dataFile) ? JSON.parse(readFileSync(dataFile, 'utf8')) : [];

async function body(request) {
  const chunks = [];
  let length = 0;
  for await (const chunk of request) {
    length += chunk.length;
    if (length <= 4096) chunks.push(chunk);
  }
  if (length > 4096) return null;
  try { return JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch { return null; }
}

async function collection(request, response) {
  if (request.method === 'GET') return send(response, 200, load());
  if (!['POST', 'DELETE'].includes(request.method)) return send(response, 405, { error: 'Действие недоступно.' });
  if (request.headers.origin !== `http://${address}` || request.headers['content-type'] !== 'application/json') {
    return send(response, 403, { error: 'Запрос принимается только от приложения.' });
  }
  const input = await body(request);
  const clip = request.method === 'POST' && makeClip(input?.url, input?.note);
  const key = request.method === 'POST' ? clip?.key : input?.key;
  if (typeof key !== 'string' || key.length > 2048) return send(response, 400, { error: 'Проверьте ссылку и заметку.' });

  // Keep the read, update and atomic rename together, without yielding between them.
  const remaining = load().filter((item) => item.key !== key);
  if (clip && remaining.length >= 1000) return send(response, 409, { error: 'В коллекции может быть до 1000 роликов.' });
  const items = clip ? [clip, ...remaining] : remaining;
  mkdirSync(dirname(dataFile), { recursive: true });
  writeFileSync(`${dataFile}.tmp`, JSON.stringify(items, null, 2));
  renameSync(`${dataFile}.tmp`, dataFile);
  return send(response, 200, items);
}

createServer(async (request, response) => {
  response.setHeader('Cache-Control', 'no-store');
  response.setHeader('X-Content-Type-Options', 'nosniff');
  response.setHeader('Content-Security-Policy', "default-src 'self'; frame-src https://www.tiktok.com; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
  if (request.headers.host !== address) return send(response, 403, { error: 'Откройте приложение по локальному адресу.' });
  try {
    const path = new URL(request.url, `http://${address}`).pathname;
    if (path === '/api/clips') return await collection(request, response);
    if (path === '/api/health' && request.method === 'GET') return send(response, 200, { app: 'tiktok AKT', ok: true });
    const asset = assets.get(path);
    if (!asset || !['GET', 'HEAD'].includes(request.method)) return send(response, 404, { error: 'Страница не найдена.' });
    const [file, type] = asset;
    const contents = readFileSync(new URL(`./public/${file}`, import.meta.url));
    response.writeHead(200, { 'Content-Type': type, 'Content-Length': contents.length });
    response.end(request.method === 'HEAD' ? undefined : contents);
  } catch (error) {
    console.error(error.message);
    if (!response.headersSent) send(response, 500, { error: 'Ошибка локального хранилища.' });
    else response.end();
  }
}).listen(port, '127.0.0.1', () => console.log(`tiktok AKT · http://${address}`));
