// Drains the admin panel queue (an ntfy topic) into media.json on gh-pages.
// Idempotent: a message already recorded in admin-log.json is never applied twice,
// so this can run in a tight loop without a cursor file.
import fs from 'node:fs';
import crypto from 'node:crypto';

const TOPIC = process.env.ADMIN_TOPIC || '';
const SECRET = process.env.ADMIN_SECRET || '';
const LOG = 'admin-log.json';
if (!TOPIC) { console.log('ADMIN_TOPIC is not set; nothing to do'); process.exit(0); }
if (!SECRET) { console.log('ADMIN_SECRET is not set; refusing to apply anything'); process.exit(0); }

const media = JSON.parse(fs.readFileSync('media.json', 'utf8'));
const log = fs.existsSync(LOG) ? JSON.parse(fs.readFileSync(LOG, 'utf8')) : [];
const done = new Set(log.map(e => e && e.msg).filter(Boolean));

const res = await fetch('https://ntfy.sh/' + TOPIC + '/json?poll=1&since=all');
const raw = await res.text();
const events = raw.split('\n').filter(Boolean)
  .map(l => { try { return JSON.parse(l); } catch { return null; } })
  .filter(e => e && e.event === 'message' && e.message && !done.has(e.id))
  .sort((a, b) => (a.time || 0) - (b.time || 0));

let applied = 0;
let rejected = 0;
for (const e of events) {
  // The queue id is public, so it proves nothing. Every edit must carry an HMAC-SHA256 of its own
  // body, made with ADMIN_SECRET; anything else is recorded and never applied.
  let p = null;
  try {
    const outer = JSON.parse(e.message);
    const body = Buffer.from(String(outer.d || ''), 'base64').toString('utf8');
    const want = crypto.createHmac('sha256', SECRET).update(body).digest('hex');
    const got = String(outer.sig || '');
    const okSig = body.length > 0 && got.length === want.length &&
      crypto.timingSafeEqual(Buffer.from(got), Buffer.from(want));
    if (!okSig) {
      rejected++;
      log.push({ at: new Date().toISOString(), action: 'rejected', kind: 'security', title: 'رسالة من غير توقيع صحيح — اترفضت', id: '', msg: e.id });
      continue;
    }
    p = JSON.parse(body);
  } catch {
    rejected++;
    log.push({ at: new Date().toISOString(), action: 'rejected', kind: 'security', title: 'رسالة مش مقروءة — اترفضت', id: '', msg: e.id });
    continue;
  }
  if (p.action === 'banner' && e.attachment && e.attachment.url) {
    const img = await fetch(e.attachment.url);
    const buf = Buffer.from(await img.arrayBuffer());
    fs.mkdirSync('assets/banners', { recursive: true });
    const ext = /png/i.test(e.attachment.type || '') ? '.png' : '.jpg';
    const rel = 'assets/banners/banner' + ext;
    fs.writeFileSync(rel, buf);
    media.banner = {
      image: 'https://kingkora-app.pages.dev/' + rel,
      link: p.link || '',
      enabled: p.enabled !== false,
      at: new Date().toISOString()
    };
    log.push({ at: new Date().toISOString(), action: 'banner', kind: 'banner', title: p.link || rel, id: 'banner', msg: e.id });
    applied++;
    continue;
  }
  if (p.action === 'ads' && p.ads) {
    media.ads = { enabled: p.ads.enabled !== false, banner: p.ads.banner !== false, interstitial: p.ads.interstitial !== false };
    log.push({ at: new Date().toISOString(), action: 'ads', kind: 'ads', title: JSON.stringify(media.ads), id: 'ads', msg: e.id });
    applied++;
    continue;
  }
  if (p.action === 'sections' && Array.isArray(p.sections)) {
    media.sections = p.sections.filter(x => x && x.key).map(x => ({ key: String(x.key), label: String(x.label || x.key), kind: x.kind === 'series' ? 'series' : 'movies' }));
    log.push({ at: new Date().toISOString(), action: 'sections', kind: 'sections', title: media.sections.map(x => x.label).join(' · '), id: 'sections', msg: e.id });
    applied++;
    continue;
  }
  const kind = p.kind === 'series' ? 'series' : p.kind === 'channels' ? 'channels' : 'movies';
  const list = media[kind] || (media[kind] = []);
  const item = p.item || {};
  if (p.action === 'delete') {
    const i = list.findIndex(x => x && x.id === p.id);
    if (i >= 0) {
      log.push({ at: new Date().toISOString(), action: p.note ? 'delete (' + p.note + ')' : 'delete', kind, title: list[i].title, id: p.id, msg: e.id });
      list.splice(i, 1);
      applied++;
    } else {
      log.push({ at: new Date().toISOString(), action: 'delete-skipped', kind, id: p.id, msg: e.id });
    }
  } else if (p.action === 'upsert' && item.id) {
    const i = list.findIndex(x => x && x.id === item.id);
    if (i >= 0) {
      list[i] = item;
      log.push({ at: new Date().toISOString(), action: 'update', kind, title: item.title, id: item.id, msg: e.id });
    } else {
      list.unshift(item);
      log.push({ at: new Date().toISOString(), action: 'add', kind, title: item.title, id: item.id, msg: e.id });
    }
    applied++;
  }
}

if (applied) {
  media.version = (media.version || 1) + 1;
  media.updated = new Date().toISOString().slice(0, 10);
  fs.writeFileSync('media.json', JSON.stringify(media, null, 1));
  console.log('applied ' + applied + ' edit(s); media.json version ' + media.version);
}
if (applied || rejected) {
  fs.writeFileSync(LOG, JSON.stringify(log.slice(-500), null, 1));
}
if (!applied) console.log('nothing applied' + (rejected ? '; rejected ' + rejected : ''));
