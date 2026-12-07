// يبني news.json: عناوين كورة مصرية وعربية وعالمية من Google News RSS (روابط للمصدر الأصلي).
const UA = 'Mozilla/5.0 (compatible; KingKoraBot/1.0)';
const CATS = [
  { id: 'egypt', qs: ['الدوري المصري', 'الأهلي الزمالك'] },
  { id: 'arab',  qs: ['الدوري السعودي', 'كرة القدم العربية'] },
  { id: 'world', qs: ['دوري أبطال أوروبا', 'كرة القدم العالمية'] },
];
const LIMIT = 24;

function dec(s) {
  return String(s || '')
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"')
    .replace(/&#0?39;/g, "'").replace(/&apos;/g, "'").replace(/&amp;/g, '&')
    .replace(/<[^>]+>/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}
async function get(url) {
  const c = new AbortController();
  const t = setTimeout(() => c.abort(), 20000);
  try {
    const r = await fetch(url, { headers: { 'User-Agent': UA }, signal: c.signal });
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return await r.text();
  } finally { clearTimeout(t); }
}
function parse(txt) {
  const out = [];
  for (const m of txt.matchAll(/<item>([\s\S]*?)<\/item>/g)) {
    const b = m[1];
    let title = dec((b.match(/<title>([\s\S]*?)<\/title>/) || [])[1]);
    const link = ((b.match(/<link>([\s\S]*?)<\/link>/) || [])[1] || '').trim();
    const pub = ((b.match(/<pubDate>([\s\S]*?)<\/pubDate>/) || [])[1] || '').trim();
    let src = dec((b.match(/<source[^>]*>([\s\S]*?)<\/source>/) || [])[1]);
    src = (src || '').replace(/^https?:\/\//, '').replace(/^www\./, '').replace(/\/$/, '').replace(/\/.*$/, '').trim();
    if (!title || !link) continue;
    // Google News appends " - source" to the title
    if (src && title.endsWith(' - ' + src)) title = title.slice(0, -(src.length + 3)).trim();
    const ts = pub ? new Date(pub) : null;
    if (ts && !isNaN(ts) && Date.now() - ts.getTime() > 1000 * 3600 * 24 * 14) continue;
    out.push({ title: title.slice(0, 160), url: link, source: src || 'أخبار جوجل', ts: ts && !isNaN(ts) ? ts.toISOString() : null });
  }
  return out;
}
const out = { generatedAt: new Date().toISOString(), source: 'Google News RSS', categories: {} };
for (const c of CATS) {
  let items = [];
  for (const q of c.qs) {
    const url = `https://news.google.com/rss/search?q=${encodeURIComponent(q)}&hl=ar&gl=EG&ceid=EG:ar`;
    for (let attempt = 0; attempt < 2; attempt++) {
      try { const got = parse(await get(url)); if (got.length) { items = items.concat(got); break; } } catch (e) {}
    }
  }
  items.sort((a, b) => new Date(b.ts || 0) - new Date(a.ts || 0));
  const seen = new Set(); const clean = [];
  for (const it of items) {
    const k = it.title.slice(0, 60);
    if (seen.has(k)) continue;
    seen.add(k); clean.push(it);
    if (clean.length >= LIMIT) break;
  }
  out.categories[c.id] = clean;
}
process.stdout.write(JSON.stringify(out, null, 1));
