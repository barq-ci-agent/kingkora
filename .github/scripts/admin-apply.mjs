// Drains the admin panel queue (an ntfy topic) into media.json on gh-pages.
// No credential ever reaches the browser: the panel only publishes a JSON message.
import fs from 'node:fs';

const TOPIC = process.env.ADMIN_TOPIC || '';
const STATE = 'admin-state.json';
const LOG = 'admin-log.json';

if (!TOPIC) { console.log('ADMIN_TOPIC is not set; nothing to do'); process.exit(0); }

let state = fs.existsSync(STATE) ? JSON.parse(fs.readFileSync(STATE, 'utf8')) : { since: 'all', seen: [] };
if (typeof state.since === 'string' && state.since !== 'all' && !/^\d+$/.test(state.since)) state.since = 'all';
const media = JSON.parse(fs.readFileSync('media.json', 'utf8'));
const log = fs.existsSync(LOG) ? JSON.parse(fs.readFileSync(LOG, 'utf8')) : [];

const url = 'https://ntfy.sh/' + TOPIC + '/json?poll=1&since=' + encodeURIComponent(state.since || 'all');
const res = await fetch(url);
const raw = await res.text();
const events = raw.split('\n').filter(Boolean)
  .map(l => { try { return JSON.parse(l); } catch { return null; } })
  .filter(e => e && e.event === 'message' && e.message);

let applied = 0;
for (const e of events) {
  if (state.seen.includes(e.id)) continue;
  let p;
  try { p = JSON.parse(e.message); } catch { state.seen.push(e.id); continue; }
  const kind = p.kind === 'series' ? 'series' : p.kind === 'channels' ? 'channels' : 'movies';
  const list = media[kind] || (media[kind] = []);
  const item = p.item || {};
  if (p.action === 'delete') {
    const i = list.findIndex(x => x && x.id === p.id);
    if (i >= 0) {
      log.push({ at: new Date().toISOString(), action: 'delete', kind, title: list[i].title, id: p.id, msg: e.id });
      list.splice(i, 1);
      applied++;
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
  state.seen.push(e.id);
}

state.seen = state.seen.slice(-200);
state.since = Math.floor(Date.now() / 1000) - 3600;

if (applied) {
  media.version = (media.version || 1) + 1;
  media.updated = new Date().toISOString().slice(0, 10);
  fs.writeFileSync('media.json', JSON.stringify(media, null, 1));
  fs.writeFileSync(LOG, JSON.stringify(log.slice(-500), null, 1));
  console.log('applied ' + applied + ' edit(s); media.json version ' + media.version);
} else {
  console.log('nothing queued');
}
fs.writeFileSync(STATE, JSON.stringify(state, null, 1));
