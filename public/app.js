import { makeClip, sharedClip } from './clips.mjs';
import { startGlyph } from './glyph.js';

const el = (id) => document.getElementById(id);
const phone = location.hostname === 'akt.local';
const android = navigator.userAgent.includes('AKT-Android/');
const storageSwitch = el('storage-switch');
if (android) {
  storageSwitch.textContent = phone ? 'Коллекция ПК ↗' : 'Коллекция телефона ↗';
  storageSwitch.href = phone ? 'http://127.0.0.1:4178/' : 'https://akt.local/index.html';
  storageSwitch.hidden = false;
}
el('about-link').addEventListener('click', () => { el('thanks').open = true; });
const connection = el('connection');
const status = el('status');
const form = el('add-form');
const urlInput = el('clip-url');
const noteInput = el('note');
const library = el('clips');
const search = el('search');
const mode = el('glyph-mode');
const pulse = el('pulse');
const dialog = el('player');
const playerBody = el('player-body');
const timerToggle = el('timer-toggle');
const timerStatus = el('timer-status');
const seconds = el('seconds');
let clips = [];
let ready = false;
let changes = Promise.resolve();
let deadline = 0;
let total = 1;
let timerTick;
let signal = '';
let clearSignal;

function show(element, message) {
  element.textContent = message;
  element.hidden = !message;
}

function readLocal(key, fallback) {
  try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; }
}

async function request(method, value) {
  if (phone) {
    const stored = readLocal('akt-clips', []);
    if (method === 'GET') return stored;
    if (method === 'POST' && stored.length >= 1000 && !stored.some(({ key }) => key === value.key)) throw new Error('В коллекции может быть до 1000 роликов.');
    const changed = method === 'POST'
      ? [value, ...stored.filter(({ key }) => key !== value.key)]
      : stored.filter(({ key }) => key !== value.key);
    localStorage.setItem('akt-clips', JSON.stringify(changed));
    return changed;
  }
  const response = await fetch('/api/clips', {
    method,
    ...(value && { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(value) }),
  });
  const result = await response.json();
  if (!response.ok) throw new Error(result.error);
  return result;
}

function change(method, value) {
  const pending = changes.then(async () => {
    clips = await request(method, value);
    render();
  });
  changes = pending.catch(() => {});
  return pending;
}

function animate(kind, duration) {
  clearTimeout(clearSignal);
  signal = kind;
  clearSignal = setTimeout(() => { signal = ''; }, duration);
}

function openClip(clip) {
  const frame = document.createElement('iframe');
  frame.title = 'Плеер TikTok';
  frame.src = `https://www.tiktok.com/player/v1/${clip.id}`;
  frame.allow = 'fullscreen';
  frame.allowFullscreen = true;
  const link = document.createElement('a');
  link.href = clip.url;
  if (!android) link.target = '_blank';
  link.rel = 'noopener noreferrer';
  link.textContent = 'Открыть в TikTok';
  playerBody.replaceChildren(frame, link);
  dialog.showModal();
}

dialog.addEventListener('close', () => playerBody.replaceChildren());

function render() {
  const query = search.value.trim().toLocaleLowerCase();
  const shown = clips.filter(({ url, author, note }) => `${url} ${author} ${note}`.toLocaleLowerCase().includes(query));
  el('count').textContent = clips.length;
  el('search-wrap').hidden = clips.length === 0;
  library.replaceChildren();
  if (!shown.length) {
    const empty = document.createElement('p');
    empty.className = 'empty';
    empty.textContent = clips.length ? 'По этому запросу ничего не найдено.' : 'Сохранённые ролики появятся здесь.';
    library.append(empty);
    return;
  }
  for (const clip of shown) {
    const row = document.createElement('article');
    row.className = 'clip';
    const title = document.createElement('p');
    title.className = 'clip-name';
    title.textContent = clip.author || 'Короткая ссылка TikTok';
    const note = document.createElement('p');
    note.textContent = clip.note || clip.url;
    const actions = document.createElement('div');
    actions.className = 'clip-actions';
    if (clip.id) {
      const play = document.createElement('button');
      play.textContent = 'Смотреть';
      play.onclick = () => openClip(clip);
      actions.append(play);
    }
    const external = document.createElement('a');
    external.href = clip.url;
    external.textContent = 'В TikTok ↗';
    if (!android) external.target = '_blank';
    external.rel = 'noopener noreferrer';
    const remove = document.createElement('button');
    remove.textContent = 'Убрать';
    remove.onclick = async () => {
      remove.disabled = true;
      try {
        await change('DELETE', { key: clip.key });
        show(status, 'Ролик убран из коллекции.');
      } catch (error) {
        remove.disabled = false;
        show(status, `Сбой удаления. ${error.message}`);
      }
    };
    actions.append(external, remove);
    row.append(title, note, actions);
    library.append(row);
  }
}

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (!ready) return;
  const clip = makeClip(urlInput.value, noteInput.value);
  if (!clip) {
    show(status, 'Вставьте ссылку на ролик или короткую ссылку TikTok.');
    urlInput.focus();
    return;
  }
  const submit = form.querySelector('button');
  submit.disabled = true;
  try {
    await change('POST', clip);
    form.reset();
    search.value = '';
    render();
    show(status, 'Ролик сохранён.');
    if (pulse.checked) animate('saved', 2200);
  } catch (error) {
    show(status, `Сбой сохранения. ${error.message}`);
  } finally {
    submit.disabled = false;
  }
});

search.addEventListener('input', render);
const settings = readLocal('akt-glyph', {});
mode.value = ['orbit', 'signal', 'heart'].includes(settings.mode) ? settings.mode : 'orbit';
pulse.checked = settings.pulse !== false;
function saveSettings() {
  try { localStorage.setItem('akt-glyph', JSON.stringify({ mode: mode.value, pulse: pulse.checked })); }
  catch { show(status, 'Хранилище настроек недоступно.'); }
}
mode.addEventListener('change', saveSettings);
pulse.addEventListener('change', saveSettings);

function stopTimer(message) {
  clearInterval(timerTick);
  deadline = 0;
  seconds.disabled = false;
  timerToggle.textContent = 'Старт';
  show(timerStatus, message);
}

el('timer-form').addEventListener('submit', (event) => {
  event.preventDefault();
  if (deadline) { stopTimer('Таймер остановлен.'); return; }
  total = Number(seconds.value);
  deadline = Date.now() + total * 1000;
  seconds.disabled = true;
  timerToggle.textContent = 'Стоп';
  show(timerStatus, `Таймер запущен на ${total} с.`);
  timerTick = setInterval(() => {
    if (Date.now() < deadline) return;
    stopTimer('Время вышло.');
    animate('done', 3000);
  }, 100);
});

startGlyph(el('matrix'), () => {
  const remaining = deadline ? Math.max(0, Math.ceil((deadline - Date.now()) / 1000)) : null;
  const label = { saved: 'СОХРАНЕНО', done: 'ВРЕМЯ ВЫШЛО' }[signal] || (deadline ? `ТАЙМЕР · ${remaining} С` : 'РЕЖИМ ОЖИДАНИЯ');
  const glyphState = el('glyph-state');
  if (glyphState.textContent !== label) glyphState.textContent = label;
  return { mode: mode.value, signal, remaining, total };
});

window.aktShare = (text) => {
  const url = sharedClip(text);
  if (!url) { show(status, 'В отправленном тексте нет ссылки TikTok.'); return; }
  urlInput.value = url;
  urlInput.focus();
};
if (typeof window.aktIncoming === 'string') {
  window.aktShare(window.aktIncoming);
  delete window.aktIncoming;
}

try {
  clips = await request('GET');
  ready = true;
  connection.dataset.ready = 'true';
  connection.textContent = phone ? 'На телефоне' : 'Сервер на ПК';
  render();
} catch {
  connection.textContent = 'Хранилище недоступно';
  show(status, 'Обновите страницу после запуска локального сервера.');
  form.querySelector('button').disabled = true;
}
