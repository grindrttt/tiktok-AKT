const hosts = new Set(['tiktok.com', 'www.tiktok.com', 'm.tiktok.com', 'vm.tiktok.com', 'vt.tiktok.com']);

export function parseClip(input) {
  if (typeof input !== 'string' || input.length > 2048) return null;
  let link;
  try { link = new URL(input.trim()); } catch { return null; }
  if (link.protocol !== 'https:' || !hosts.has(link.hostname) || link.port || link.username || link.password) return null;
  const post = link.pathname.match(/^\/@([A-Za-z0-9._]{1,32})\/(video|photo)\/(\d{10,24})\/?$/);
  if (post) {
    const [, author, type, id] = post;
    return { key: id, url: `https://www.tiktok.com/@${author}/${type}/${id}`, author: `@${author}`, id };
  }
  const short = ['vm.tiktok.com', 'vt.tiktok.com'].includes(link.hostname)
    ? link.pathname.match(/^\/([A-Za-z0-9]{4,48})\/?$/)
    : link.pathname.match(/^\/t\/([A-Za-z0-9]{4,48})\/?$/);
  if (!short) return null;
  const url = `${link.origin}${link.pathname.replace(/\/$/, '')}/`;
  return { key: url, url, author: '', id: '' };
}

export function makeClip(input, note = '') {
  const clip = parseClip(input);
  if (!clip || typeof note !== 'string' || note.length > 180) return null;
  return { ...clip, note: note.trim() };
}

export function sharedClip(text) {
  for (const candidate of text.match(/https:\/\/[^\s<>"']+/g) ?? []) {
    const clip = parseClip(candidate.replace(/[).,!?]+$/, ''));
    if (clip) return clip.url;
  }
  return '';
}
