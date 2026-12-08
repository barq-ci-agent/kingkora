// Pulls everything the admin panel needs out of one pasted link.
// Runs as a Cloudflare Pages Function: /api/extract?url=...
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';

const YT = /(?:youtube\.com\/(?:watch\?(?:.*&)?v=|embed\/|shorts\/|live\/)|youtu\.be\/)([\w-]{11})/i;

function clean(s) {
  if (!s) return '';
  return s.replace(/<[^>]*>/g, ' ')
    .replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ').trim();
}

function meta(html, prop) {
  const pats = [
    new RegExp('<meta[^>]+(?:property|name)=["\\\']' + prop + '["\\\'][^>]*content=["\\\']([^"\\\']*)', 'i'),
    new RegExp('<meta[^>]+content=["\\\']([^"\\\']*)["\\\'][^>]*(?:property|name)=["\\\']' + prop + '["\\\']', 'i')
  ];
  for (const p of pats) { const m = html.match(p); if (m && m[1]) return clean(m[1]); }
  return '';
}

function absolute(u, base) {
  try { return new URL(u, base).toString(); } catch (e) { return ''; }
}

function jsonLd(html) {
  const out = [];
  const re = /<script[^>]+application\/ld\+json[^>]*>([\s\S]*?)<\/script>/gi;
  let m;
  while ((m = re.exec(html))) {
    try {
      let j = JSON.parse(m[1].trim());
      const walk = (o) => {
        if (!o) return;
        if (Array.isArray(o)) { o.forEach(walk); return; }
        if (typeof o === 'object') {
          if (o['@type'] && /Movie|TVSeries|TVSeason|VideoObject|Episode/i.test(String(o['@type']))) out.push(o);
          if (o['@graph']) walk(o['@graph']);
        }
      };
      walk(j);
    } catch (e) {}
  }
  return out;
}

function playersFrom(html, base) {
  const found = [];
  const push = (url, label) => {
    const u = absolute(url, base);
    if (!u || found.some(f => f.url === u)) return;
    if (/^data:/i.test(u)) return;
    found.push({ label: label || ('سيرفر ' + (found.length + 1)), url: u });
  };
  let m;
  const iframe = /<iframe[^>]+src=["']([^"']+)["']/gi;
  while ((m = iframe.exec(html))) push(m[1]);
  const source = /<(?:source|video)[^>]+src=["']([^"']+)["']/gi;
  while ((m = source.exec(html))) push(m[1]);
  const stream = /["'](https?:\/\/[^"'\s]+?\.(?:m3u8|mp4)(?:\?[^"'\s]*)?)["']/gi;
  while ((m = stream.exec(html))) push(m[1]);
  return found.slice(0, 12);
}

async function get(url, opts) {
  return fetch(url, Object.assign({
    headers: { 'user-agent': UA, 'accept-language': 'ar,en;q=0.8', cookie: 'CONSENT=YES+cb; SOCS=CAI' },
    redirect: 'follow'
  }, opts || {}));
}

async function fromYouTube(id, url) {
  const r = await get('https://www.youtube.com/oembed?format=json&url=' + encodeURIComponent('https://www.youtube.com/watch?v=' + id));
  let title = '', author = '', poster = 'https://i.ytimg.com/vi/' + id + '/hqdefault.jpg';
  if (r.ok) {
    const j = await r.json();
    title = j.title || ''; author = j.author_name || '';
    poster = j.thumbnail_url || poster;
  }
  return {
    kind: 'youtube', source: 'YouTube', title, poster, plot: '', year: '',
    sources: { title: 'YouTube oEmbed', poster: 'صورة يوتيوب', plot: 'مش موجود', year: 'مش موجود', players: 'لينك الفيديو' },
    players: [{ label: 'يوتيوب', url: 'https://www.youtube.com/watch?v=' + id, yt: id }],
    episodes: [], channel: author, note: ''
  };
}

async function fromPlaylist(url) {
  const r = await get(url + (url.includes('?') ? '&' : '?') + 'hl=en&gl=US');
  const html = await r.text();
  const title = clean(meta(html, 'og:title') || (html.match(/<title[^>]*>([\s\S]*?)<\/title>/i) || [])[1] || '');
  const poster = absolute(meta(html, 'og:image'), url);
  const episodes = [];
  const seen = new Set();
  const re = /"playlistVideoRenderer":\{[\s\S]{0,1200}?"videoId":"([\w-]{11})"[\s\S]{0,800}?"title":\{"runs":\[\{"text":"((?:[^"\\]|\\.)*)"/g;
  let m;
  while ((m = re.exec(html)) && episodes.length < 300) {
    if (seen.has(m[1])) continue;
    seen.add(m[1]);
    let t = m[2];
    try { t = JSON.parse('"' + t + '"'); } catch (e) {}
    episodes.push({ title: t, yt: m[1] });
  }
  if (!episodes.length) {
    const re2 = /"videoId":"([\w-]{11})"/g;
    while ((m = re2.exec(html)) && episodes.length < 300) {
      if (seen.has(m[1])) continue;
      seen.add(m[1]);
      episodes.push({ title: 'حلقة ' + (episodes.length + 1), yt: m[1] });
    }
  }
  return {
    kind: 'playlist', source: 'YouTube', title, poster, plot: '', year: '',
    sources: { title: 'og:title', poster: 'og:image', plot: 'مش موجود', year: 'مش موجود', episodes: 'صفحة قائمة التشغيل' },
    players: [], episodes,
    channel: '', note: episodes.length ? '' : 'مقدرتش أطلع حلقات من اللينك ده.'
  };
}

async function fromPage(url) {
  let r;
  try { r = await get(url); } catch (e) {
    return { error: 'unreachable', note: 'الموقع مش راضي يفتح من السيرفر.' };
  }
  const html = await r.text();
  if (/Just a moment\.\.\.|cf-browser-verification|Enable JavaScript and cookies to continue/i.test(html.slice(0, 4000))) {
    return { error: 'blocked', source: new URL(url).hostname, note: 'الموقع ده بيرفض السحب الآلي (حماية Cloudflare). هات الاسم والبوستر بإيدك أو استخدم لينك يوتيوب.' };
  }
  const ld = jsonLd(html);
  const movie = ld.find(o => /Movie|TVSeries|TVSeason/i.test(String(o['@type']))) || {};
  const src = {};

  let title = clean(movie.name || '');
  if (title) src.title = 'JSON-LD';
  if (!title) { title = meta(html, 'og:title'); if (title) src.title = 'og:title'; }
  if (!title) { title = meta(html, 'twitter:title'); if (title) src.title = 'twitter:title'; }
  if (!title) {
    const t = (html.match(/<title[^>]*>([\s\S]*?)<\/title>/i) || [])[1] || '';
    title = clean(t);
    if (title) src.title = 'عنوان الصفحة';
  }

  let poster = meta(html, 'og:image');
  if (poster) src.poster = 'og:image';
  if (!poster) { poster = meta(html, 'twitter:image'); if (poster) src.poster = 'twitter:image'; }
  if (!poster && movie.image) { poster = typeof movie.image === 'string' ? movie.image : (movie.image.url || ''); if (poster) src.poster = 'JSON-LD'; }
  poster = absolute(poster, url);

  let plot = clean(movie.description || '');
  if (plot) src.plot = 'JSON-LD';
  if (!plot) { plot = clean(meta(html, 'og:description')); if (plot) src.plot = 'og:description'; }
  if (!plot) { plot = clean(meta(html, 'description')); if (plot) src.plot = 'meta description'; }

  let year = String(movie.datePublished || '').slice(0, 4);
  if (year) src.year = 'JSON-LD';
  if (!year) { year = (title.match(/\((\d{4})\)/) || [])[1] || ''; if (year) src.year = 'من العنوان'; }

  const players = playersFrom(html, url);
  if (players.length) src.players = 'الصفحة نفسها (iframe / m3u8 / mp4)';

  let note = '';
  if (!title && !players.length) note = 'الموقع ده مش بيرجّع بيانات للقراءة (محتاج جافاسكريبت أو مانع سحب).';
  else if (!players.length) note = 'لقيت الاسم والبوستر بس مفيش مشغل واضح في الصفحة.';
  return {
    kind: 'page', source: new URL(url).hostname.replace(/^www\./, ''),
    title, poster, plot, year, players, episodes: [], channel: '', note, sources: src
  };
}

export async function extract(raw) {
  let url = String(raw || '').trim();
  if (!url) return { error: 'empty', note: 'مفيش لينك.' };
  if (!/^https?:\/\//i.test(url)) url = 'https://' + url;
  let parsed;
  try { parsed = new URL(url); } catch (e) { return { error: 'bad_url', note: 'اللينك مش صحيح.' }; }

  if (/(?:^|\.)youtube\.com$|(?:^|\.)youtu\.be$/i.test(parsed.hostname)) {
    const id = (url.match(YT) || [])[1];
    if (id) return Object.assign(await fromYouTube(id, url), { url });
    if (/[?&]list=/.test(url)) return Object.assign(await fromPlaylist(url), { url });
    return { error: 'yt_no_id', url, note: 'لينك يوتيوب من غير فيديو أو قائمة.' };
  }
  if (/\.(mp4|m3u8|mkv|webm)(\?|$)/i.test(url)) {
    const name = decodeURIComponent(parsed.pathname.split('/').pop() || 'فيديو').replace(/\.[a-z0-9]+$/i, '');
    return { kind: 'file', source: parsed.hostname, title: name.replace(/[-_]+/g, ' '), poster: '', plot: '', year: '',
      players: [{ label: 'سيرفر مباشر', url }], episodes: [], channel: '', note: '', url,
      sources: { title: 'اسم الملف', poster: 'مش موجود', plot: 'مش موجود', year: 'مش موجود', players: 'لينك مباشر' } };
  }
  return Object.assign(await fromPage(url), { url });
}

export async function onRequest(context) {
  const url = new URL(context.request.url).searchParams.get('url') || '';
  let out;
  try { out = await extract(url); } catch (e) { out = { error: 'failed', note: 'حصل خطأ وأنا بسحب: ' + (e && e.message ? e.message : 'unknown') }; }
  return new Response(JSON.stringify(out), { headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } });
}
