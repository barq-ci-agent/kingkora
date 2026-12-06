import { chromium } from 'playwright';

const url = (process.env.TARGET_URL || process.argv[2] || '').trim();
const id  = (process.env.REQ_ID || process.argv[3] || '').trim();
const out = { id, url, at: new Date().toISOString(), status: 'ok', message: '', links: [] };
const seen = new Map();
const MEDIA = /\.(m3u8|mp4|mpd|webm|mkv|m4v)(\?|#|$)/i;

function norm(u) {
  if (!u || typeof u !== 'string') return '';
  u = u.trim();
  if (u.startsWith('//')) u = 'https:' + u;
  if (!/^https?:\/\//i.test(u)) return '';
  if (u.length > 1200) return '';
  return u;
}
function kindOf(u) {
  if (/\.m3u8(\?|#|$)/i.test(u)) return 'hls';
  if (/\.mp4(\?|#|$)/i.test(u)) return 'mp4';
  if (/\.mpd(\?|#|$)/i.test(u)) return 'web';
  return 'web';
}
function add(u, source, type) {
  u = norm(u); if (!u) return;
  if (/\.(png|jpe?g|gif|webp|svg|css|js|woff2?|ttf|ico)(\?|#|$)/i.test(u)) return;
  if (seen.has(u)) return;
  seen.set(u, { type: type || kindOf(u), url: u, source });
}

if (!/^https?:\/\//i.test(url)) {
  console.log(JSON.stringify({ ...out, status: 'error', message: 'اللينك مش صحيح' }));
  process.exit(0);
}

let browser;
try {
  browser = await chromium.launch({ args: ['--no-sandbox'] });
  const ctx = await browser.newContext({
    userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36',
    locale: 'ar-EG', viewport: { width: 1280, height: 800 }
  });
  const page = await ctx.newPage();
  let httpStatus = 0;
  page.on('request', r => {
    const u = r.url();
    if (MEDIA.test(u)) add(u, 'طلب شبكة');
  });
  page.on('response', r => {
    const u = r.url(), ct = (r.headers()['content-type'] || '');
    if (/mpegurl|video\/|dash\+xml/i.test(ct)) add(u, 'رد فيديو');
  });
  try {
    const resp = await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 35000 });
    httpStatus = resp ? resp.status() : 0;
  } catch (e) { /* نكمل */ }
  await page.waitForTimeout(5000);

  // حاول تشغيل المشغل
  for (const sel of ['video', '[class*=play i]', '[id*=play i]', 'button[aria-label*="play" i]', '.vjs-big-play-button']) {
    try { await page.click(sel, { timeout: 1500 }); await page.waitForTimeout(1500); break; } catch (e) {}
  }
  await page.waitForTimeout(6000);

  // اقرا الصفحة نفسها
  const dom = await page.evaluate(() => {
    const o = { vids: [], ifr: [], anc: [], html: '' };
    document.querySelectorAll('video').forEach(v => { if (v.src) o.vids.push(v.src); if (v.currentSrc) o.vids.push(v.currentSrc); });
    document.querySelectorAll('source').forEach(s => { if (s.src) o.vids.push(s.src); });
    document.querySelectorAll('iframe').forEach(f => { if (f.src) o.ifr.push(f.src); });
    document.querySelectorAll('a[href]').forEach(a => { const h = a.href; if (/\.(m3u8|mp4|mpd)(\?|#|$)/i.test(h)) o.anc.push(h); });
    o.html = (document.documentElement.innerHTML || '').slice(0, 900000);
    return o;
  }).catch(() => ({ vids: [], ifr: [], anc: [], html: '' }));

  dom.vids.forEach(u => add(u, 'مشغل الصفحة'));
  dom.anc.forEach(u => add(u, 'رابط في الصفحة'));
  dom.ifr.forEach(u => { if (MEDIA.test(u)) add(u, 'iframe'); });

  const rx = /https?:\/\/[^\s"'\\<>()]+?\.(?:m3u8|mp4|mpd)[^\s"'\\<>()]*/gi;
  let m, n = 0;
  while ((m = rx.exec(dom.html)) && n < 200) { add(m[0], 'داخل كود الصفحة'); n++; }

  let text = '';
  try { text = await page.evaluate(() => document.body ? document.body.innerText.slice(0, 4000) : ''); } catch (e) { text = ''; }
  const blocked = /just a moment|attention required|access denied|forbidden|are you a robot|captcha|cloudflare/i.test(text) || [401, 403, 429, 503].includes(httpStatus);

  if (seen.size === 0) {
    out.status = blocked ? 'blocked' : 'empty';
    out.message = blocked
      ? 'الموقع ده مش بيدّي لينكات (محمي أو رافض الزيارة)'
      : 'مفيش لينكات تشغيل ظاهرة في الصفحة دي. جرّب صفحة المشاهدة نفسها مش الرئيسية.';
  }
  const prio = { hls: 0, mp4: 1, web: 2 };
  out.links = [...seen.values()]
    .filter(x => !/google|gstatic|doubleclick|googletagmanager|facebook\.com\/tr|analytics/i.test(x.url))
    .sort((a, b) => (prio[a.type] ?? 3) - (prio[b.type] ?? 3))
    .slice(0, 40);
  if (!out.links.length && out.status === 'ok') { out.status = 'empty'; out.message = 'مفيش لينكات تشغيل ظاهرة في الصفحة دي.'; }
} catch (e) {
  out.status = 'error';
  out.message = 'مش قادر أفتح الصفحة: ' + (e && e.message ? String(e.message).slice(0, 160) : 'خطأ');
} finally {
  if (browser) await browser.close().catch(() => {});
}
console.log(JSON.stringify(out));
