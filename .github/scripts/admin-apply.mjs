// Drains the admin panel queue (an ntfy topic) into media.json on gh-pages.
// Idempotent: a message already recorded in admin-log.json is never applied twice,
// so this can run in a tight loop without a cursor file.
import fs from 'node:fs';

const TOPIC = process.env.ADMIN_TOPIC || '';
const LOG = 'admin-log.json';
if (!TOPIC) { console.log('ADMIN_TOPIC is not set; nothing to do'); process.exit(0); }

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
for (const e of events) {
  let p;
  try { p = JSON.parse(e.message); } catch { continue; }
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
      log.push({ at: new Date().toISOString(), action: 'delete', kind, title: list[i].title, id: p.id, msg: e.id });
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
  fs.writeFileSync(LOG, JSON.stringify(log.slice(-500), null, 1));
  console.log('applied ' + applied + ' edit(s); media.json version ' + media.version);
} else {
  console.log('nothing queued');
}
