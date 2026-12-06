// يجيب عناصر المصادر (RSS / JSON / ملف روابط) ويكتبها في feed.json
const SITE = process.env.KK_SITE || 'https://barq-ci-agent.github.io/kingkora';
const UA = 'Mozilla/5.0 (compatible; KingKoraBot/1.0)';

function dec(s) {
  return String(s || '')
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"')
    .replace(/&#0?39;/g, "'").replace(/&apos;/g, "'").replace(/&amp;/g, '&')
    .replace(/<[^>]+>/g, '')
    .trim();
}
function ytId(u) {
  const m = String(u || '').match(/(?:youtube\.com\/(?:watch\?[^#]*v=|embed\/|shorts\/|live\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/);
  return m ? m[1] : '';
}
async function get(url) {
  const c = new AbortController();
  const t = setTimeout(() => c.abort(), 20000);
  try {
    const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: c.signal, redirect: 'follow' });
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return await r.text();
  } finally { clearTimeout(t); }
}
function parseRSS(txt) {
  const out = [];
  const blocks = txt.match(/<(item|entry)[\s>][\s\S]*?<\/(item|entry)>/g) || [];
  for (const b of blocks) {
    const title = dec((b.match(/<title[^>]*>([\s\S]*?)<\/title>/) || [])[1]);
    const vid = ((b.match(/<yt:videoId>([\s\S]*?)<\/yt:videoId>/) || [])[1] || '').trim();
    const href = (b.match(/<link[^>]*href="([^"]+)"/) || [])[1] || '';
    const linkTxt = ((b.match(/<link>([\s\S]*?)<\/link>/) || [])[1] || '').trim();
    const guid = ((b.match(/<guid[^>]*>([\s\S]*?)<\/guid>/) || [])[1] || '').trim();
    const url = href || linkTxt || guid;
    if (!title) continue;
    out.push({ title: title.slice(0, 120), url, videoId: vid || ytId(url) });
  }
  return out;
}
function findArray(o, d = 0) {
  if (d > 3 || !o || typeof o !== 'object') return null;
  if (Array.isArray(o)) return o.length && typeof o[0] === 'object' ? o : null;
  for (const k of ['items', 'data', 'results', 'videos', 'entries', 'posts', 'list', 'records', 'feed']) {
    if (o[k]) { const a = findArray(o[k], d + 1); if (a) return a; }
  }
  for (const k in o) if (Array.isArray(o[k]) && o[k].length && typeof o[k][0] === 'object') return o[k];
  return null;
}
function parseJSON(txt) {
  const j = JSON.parse(txt);
  const arr = findArray(j) || [];
  const out = [];
  for (const o of arr) {
    const title = dec(o.title || o.name || o.label || o.headline || o.caption || '');
    const url = String(o.url || o.link || o.embed_url || o.permalink || o.file || o.src || o.video || o.media || '');
    const direct = String(o.videoId || o.video_id || o.youtube_id || o.yt || '');
    if (!title) continue;
    out.push({ title: title.slice(0, 120), url, videoId: direct || ytId(url) });
  }
  return out;
}
async function main() {
  let sources = [];
  try {
    const raw = await get(SITE + '/sources.json?t=' + Date.now());
    sources = JSON.parse(raw);
  } catch (e) {
    sources = [];
  }
  const items = [];
  const report = [];
  for (const s of Array.isArray(sources) ? sources : []) {
    if (!s || !s.url) continue;
    try {
      const raw = await get(s.url);
      let got = [];
      if (s.type === 'links') {
        got = raw.split(/\r?\n/).map(l => l.trim()).filter(l => l.startsWith('http'))
          .map(u => ({ title: u, url: u, videoId: ytId(u) }));
      } else if (s.type === 'json' || /^[\s]*[{[]/.test(raw)) {
        got = parseJSON(raw);
      } else {
        got = parseRSS(raw);
      }
      for (const g of got) items.push({ ...g, source: s.name || s.url });
      report.push({ name: s.name || s.url, ok: true, count: got.length });
    } catch (e) {
      report.push({ name: s.name || s.url, ok: false, error: String(e.message || e) });
    }
  }
  const seen = new Set();
  const unique = [];
  for (const i of items) {
    const k = i.videoId || i.url || i.title;
    if (seen.has(k)) continue;
    seen.add(k);
    unique.push(i);
  }
  console.log(JSON.stringify({ generatedAt: new Date().toISOString(), sources: report, items: unique }, null, 1));
}
main().catch(e => { console.error('fatal', e); process.exit(1); });
