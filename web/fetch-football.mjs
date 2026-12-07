// King Kora - Egyptian Premier League feed.
// Pulls the league rounds from TheSportsDB, keeps what it already knows, and writes football.json.
// Facts only: no crests, no league marks, no photos. Arabic names and our own colours are set here.
import fs from 'fs';

const KEY = process.env.KK_API_KEY || '123';      // 123 = TheSportsDB public development key. Replace for production.
const LEAGUE = process.env.KK_LEAGUE || '4829';   // Egyptian Premier League
const SEASON = process.env.KK_SEASON || '2026-2027';
const UA = 'KingKoraBot/3.0 (+https://kingkora-app.pages.dev)';
const ROUNDS_TOTAL = 34;

const TEAMS = {
  'Al Ahly': ['الأهلي', 'أهلي', '#D32F2F'],
  'Zamalek': ['الزمالك', 'زمالك', '#E5E7EB'],
  'Pyramids': ['بيراميدز', 'بيرا', '#2563EB'],
  'Al Masry': ['المصري', 'مصري', '#059669'],
  'Smouha': ['سموحة', 'سموح', '#0EA5E9'],
  'Al Ittihad Alexandria': ['الاتحاد السكندري', 'اتحاد', '#F59E0B'],
  'Ceramica Cleopatra': ['سيراميكا كليوباترا', 'سيرا', '#7C3AED'],
  'Modern Sport': ['مودرن سبورت', 'مودرن', '#0891B2'],
  'El Gouna': ['الجونة', 'جونة', '#EA580C'],
  'Petrojet': ['بتروجت', 'بترو', '#DC2626'],
  'Ghazl El Mahalla': ['غزل المحلة', 'غزل', '#65A30D'],
  'Tala\'ea El Gaish': ['طلائع الجيش', 'طلائع', '#4F46E5'],
  'Wadi Degla': ['وادي دجلة', 'دجلة', '#0D9488'],
  'ZED': ['زد', 'زد', '#9333EA'],
  'Abou Qir Fertilizers': ['أبو قير للأسمدة', 'أبو قير', '#16A34A'],
  'National Bank of Egypt': ['البنك الأهلي', 'البنك', '#B91C1C'],
  'Asyut Petroleum': ['بترول أسيوط', 'أسيوط', '#CA8A04'],
  'Al-Mokawloon al-Arab': ['المقاولون العرب', 'مقاولون', '#475569'],
  'El Qanah': ['القناة', 'القناة', '#0284C7'],
  'ENPPI': ['إنبي', 'إنبي', '#C026D3'],
  'Ismaily': ['الإسماعيلي', 'إسماعيلي', '#F97316'],
  'Future': ['فيوتشر', 'فيوتشر', '#1D4ED8'],
  'Baladeyet El Mahalla': ['بلدية المحلة', 'بلدية', '#15803D'],
  'Haras El Hodoud': ['حرس الحدود', 'حرس', '#78350F'],
  'Olympic': ['الأولمبي', 'أولمبي', '#0F766E'],
  'El Sekka El Hadid': ['السكة الحديد', 'السكة', '#334155'],
  'Aswan': ['أسوان', 'أسوان', '#A16207'],
  'Damanhour': ['دمنهور', 'دمنهور', '#7E22CE'],
  'Proxy': ['بروكسي', 'بروكسي', '#0369A1'],
  'Kahraba Ismailia': ['كهرباء الإسماعيلية', 'كهرباء', '#B45309'],
  'Telephonat Beni Suef': ['تليفونات بني سويف', 'تليفونات', '#166534'],
  'Nogoom': ['نجوم', 'نجوم', '#9F1239'],
  'Masr El Makasa': ['مصر المقاصة', 'مقاصة', '#1E40AF'],
  'El Entag El Harby': ['الإنتاج الحربي', 'الإنتاج', '#374151'],
  'Al Nasr': ['النصر', 'النصر', '#065F46'],
  'Alexandria Sporting': ['سبورتنج', 'سبورتنج', '#BE123C'],
  'Al Nasr Lel Taa\'den': ['النصر للتعدين', 'النصر', '#065F46']
};

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function team(name) {
  const hit = TEAMS[name];
  if (hit) return { ar: hit[0], code: hit[1], color: hit[2] };
  return { ar: name, code: name.slice(0, 3), color: '#475569' };
}

async function get(url, tries = 4) {
  let wait = 8000;
  for (let i = 0; i < tries; i++) {
    try {
      const res = await fetch(url, { headers: { 'User-Agent': UA } });
      const txt = await res.text();
      if (!txt.trim().startsWith('{')) throw new Error('HTTP ' + res.status + ' (not json)');
      const j = JSON.parse(txt);
      if (j && j.error) throw new Error(String(j.error.message || j.error));
      return j;
    } catch (e) {
      if (i === tries - 1) throw e;
      await sleep(wait);
      wait = Math.min(wait * 2, 60000);
    }
  }
}

function mapEvent(e) {
  return {
    id: String(e.idEvent || ''),
    round: Number(e.intRound || 0),
    ts: String(e.strTimestamp || ''),
    home: e.strHomeTeam || '',
    away: e.strAwayTeam || '',
    hs: e.intHomeScore === null || e.intHomeScore === undefined ? null : Number(e.intHomeScore),
    as: e.intAwayScore === null || e.intAwayScore === undefined ? null : Number(e.intAwayScore),
    venue: e.strVenue || '',
    status: e.strStatus || ''
  };
}

async function main() {
  const site = process.env.KK_SITE || 'https://kingkora-app.pages.dev';
  let old = { matches: [] };
  try {
    if (site.startsWith('file:')) {
      old = JSON.parse(fs.readFileSync(site.slice(5), 'utf8'));
    } else {
      const res = await fetch(site + '/football.json?t=' + Date.now(), { headers: { 'User-Agent': UA } });
      if (res.ok) old = await res.json();
    }
  } catch (_) { /* first run */ }

  // Everything we already know, keyed by event id.
  const known = new Map();
  for (const m of [].concat(old.matches || [], old.fixtures || [], old.results || [])) {
    if (m && m.id) known.set(String(m.id), { ...mapEvent(m), ...m, id: String(m.id) });
  }

  // Which rounds to look at: around the current one, plus anything we still miss.
  let nextRound = 0;
  try {
    const j = await get(`https://www.thesportsdb.com/api/v1/json/${KEY}/eventsnextleague.php?id=${LEAGUE}`);
    const ev = (j.events || [])[0];
    if (ev) nextRound = Number(ev.intRound || 0);
  } catch (_) { /* fall back to our own data */ }
  if (!nextRound) {
    const played = [...known.values()].filter((m) => m.hs !== null && m.as !== null).map((m) => m.round);
    nextRound = played.length ? Math.max(...played) + 1 : 1;
  }
  // A fresh feed has no history yet: pull the whole season once so the table is complete.
  const fresh = !(old.matches || []).length;
  // Six rounds either side keeps the whole season filling in quickly without hammering the free key.
  const from = Number(process.env.KK_FROM || (fresh ? 1 : Math.max(1, nextRound - 6)));
  const to = Number(process.env.KK_TO || (fresh ? ROUNDS_TOTAL : Math.min(ROUNDS_TOTAL, nextRound + 6)));

  const report = [];
  for (let r = from; r <= to; r++) {
    try {
      const j = await get(`https://www.thesportsdb.com/api/v1/json/${KEY}/eventsround.php?id=${LEAGUE}&r=${r}&s=${SEASON}`);
      const ev = (j.events || []).map(mapEvent).filter((m) => m.id && m.home && m.away);
      for (const m of ev) known.set(m.id, m);
      report.push({ round: r, count: ev.length });
    } catch (e) {
      report.push({ round: r, error: String(e.message || e) });
    }
    await sleep(3000);
  }

  const all = [...known.values()].filter((m) => m.ts && m.home && m.away && m.round > 0);
  const withScore = all.filter((m) => m.hs !== null && m.as !== null);
  const fixtures = all.filter((m) => !(m.hs !== null && m.as !== null))
    .sort((a, b) => a.ts.localeCompare(b.ts));
  const results = withScore.sort((a, b) => b.ts.localeCompare(a.ts));

  // League table computed from the results we hold, so it stays complete even when a table feed is partial.
  const table = new Map();
  const row = (name) => {
    if (!table.has(name)) table.set(name, { team: name, played: 0, win: 0, draw: 0, loss: 0, gf: 0, ga: 0, points: 0 });
    return table.get(name);
  };
  for (const m of withScore) {
    const h = row(m.home), a = row(m.away);
    h.played++; a.played++;
    h.gf += m.hs; h.ga += m.as;
    a.gf += m.as; a.ga += m.hs;
    if (m.hs > m.as) { h.win++; a.loss++; h.points += 3; }
    else if (m.hs < m.as) { a.win++; h.loss++; a.points += 3; }
    else { h.draw++; a.draw++; h.points++; a.points++; }
  }
  const standings = [...table.values()]
    .sort((x, y) => (y.points - x.points) || ((y.gf - y.ga) - (x.gf - x.ga)) || (y.gf - x.gf) || x.team.localeCompare(y.team))
    .map((r, i) => ({ rank: i + 1, ...r, gd: r.gf - r.ga }));

  const names = new Set();
  for (const m of all) { names.add(m.home); names.add(m.away); }
  const teams = [...names].sort().map((n) => ({ en: n, ...team(n) }));

  const out = {
    generatedAt: new Date().toISOString(),
    source: 'TheSportsDB',
    league: {
      name: 'الدوري المصري الممتاز',
      season: SEASON.replace('-', '/'),
      seasonRaw: SEASON,
      round: nextRound,
      roundsTotal: ROUNDS_TOTAL
    },
    teams,
    fixtures: fixtures.map((m) => ({ id: m.id, round: m.round, ts: m.ts, home: m.home, away: m.away, venue: m.venue || '' })),
    results: results.map((m) => ({ id: m.id, round: m.round, ts: m.ts, home: m.home, away: m.away, hs: m.hs, as: m.as })),
    standings,
    // kept so the next run can carry forward everything it has already learned
    matches: all,
    report
  };
  fs.writeFileSync(process.argv[2] || 'football.json', JSON.stringify(out, null, 1));
  console.error('rounds', JSON.stringify(report));
  console.error('fixtures', fixtures.length, 'results', results.length, 'teams', teams.length);
}

main().catch((e) => { console.error('fatal', e); process.exit(1); });
