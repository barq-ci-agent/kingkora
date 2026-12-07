/**
 * King Kora points - server-side scaffolding only.
 *
 * What this does: creates one account per device, and credits points for a daily open, a match
 * reminder, a completed rewarded ad, and a referral on the invited user's first signup.
 *
 * What points buy: ad-free time, and nothing else. 1000 points = 7 days, 3000 points = 30 days,
 * stored as an expiry on the account. There is no payout, no withdrawal, no brand or product
 * discount and no balance-to-money conversion anywhere in this Worker.
 *
 * Every credit is idempotent through a unique (user_id, kind, ref) key and capped per Cairo day,
 * so a replayed request cannot mint points.
 */

const DAILY = { daily_open: 10, match_reminder: 5, rewarded_ad: 15, referral: 300 };
// The only things points buy: ad-free time. No cash, no payout, no products, no brands.
const PLANS = { "7": { days: 7, points: 1000 }, "30": { days: 30, points: 3000 } };
const CAPS = { daily_open: 1, match_reminder: 10, rewarded_ad: 10, referral: 1 };

const json = (body, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json; charset=utf-8" } });

const cairoDay = (ms = Date.now()) =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Cairo", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(ms));

const randomId = (n = 16) => {
  const a = new Uint8Array(n);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
};

async function earned(env, userId) {
  const row = await env.DB.prepare("SELECT COALESCE(SUM(amount),0) AS pts FROM ledger WHERE user_id = ?").bind(userId).first();
  return row ? row.pts : 0;
}

async function spent(env, userId) {
  const row = await env.DB.prepare("SELECT COALESCE(SUM(points),0) AS pts FROM redemptions WHERE user_id = ?").bind(userId).first();
  return row ? row.pts : 0;
}

async function balance(env, userId) {
  return (await earned(env, userId)) - (await spent(env, userId));
}

async function adFreeUntil(env, userId) {
  const row = await env.DB.prepare("SELECT ad_free_until FROM users WHERE id = ?").bind(userId).first();
  return row ? row.ad_free_until : 0;
}

/** POST /v1/redeem  { userId, plan }  plan is "7" (1000 pts) or "30" (3000 pts). Ad-free only. */
async function redeem(env, body) {
  const userId = String(body.userId || "").trim();
  const plan = PLANS[String(body.plan || "").trim()];
  if (!userId || !plan) return json({ error: "bad_request" }, 400);
  const user = await env.DB.prepare("SELECT id FROM users WHERE id = ?").bind(userId).first();
  if (!user) return json({ error: "no_user" }, 404);
  const bal = await balance(env, userId);
  if (bal < plan.points) return json({ error: "not_enough", balance: bal, need: plan.points }, 400);

  // Extend from now, or from the current expiry if the user already has ad-free time left.
  const now = Date.now();
  const current = await adFreeUntil(env, userId);
  const from = current > now ? current : now;
  const until = from + plan.days * 86400000;
  await env.DB.prepare("INSERT INTO redemptions (user_id, plan, days, points, created_at) VALUES (?,?,?,?,?)")
    .bind(userId, String(plan.days), plan.days, plan.points, now).run();
  await env.DB.prepare("UPDATE users SET ad_free_until = ? WHERE id = ?").bind(until, userId).run();
  return json({ redeemed: true, adFreeUntil: until, balance: await balance(env, userId) });
}

async function userByDevice(env, deviceId) {
  return env.DB.prepare("SELECT id, referral_code, referred_by, created_at FROM users WHERE device_id = ?").bind(deviceId).first();
}

/** POST /v1/user  { deviceId, referralCode? } -> creates the account once, then returns it. */
async function createUser(env, body) {
  const deviceId = String(body.deviceId || "").trim();
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(deviceId)) return json({ error: "bad_device" }, 400);

  let user = await userByDevice(env, deviceId);
  if (!user) {
    const id = randomId(8);
    const code = randomId(4).toUpperCase();
    let inviter = null;
    const wanted = String(body.referralCode || "").trim().toUpperCase();
    if (wanted) {
      const r = await env.DB.prepare("SELECT id FROM users WHERE referral_code = ?").bind(wanted).first();
      if (r && r.id !== id) inviter = r.id;
    }
    await env.DB.prepare("INSERT INTO users (id, device_id, referral_code, referred_by, created_at) VALUES (?,?,?,?,?)")
      .bind(id, deviceId, code, inviter, Date.now()).run();
    user = { id, referral_code: code, referred_by: inviter, created_at: Date.now() };
    if (inviter) {
      // Paid to the inviter only, keyed on the new user's id so it can never pay twice.
      await credit(env, inviter, "referral", id, DAILY.referral);
    }
  }
  return json({ userId: user.id, referralCode: user.referral_code, balance: await balance(env, user.id) });
}

/** One credit, idempotent and capped for the Cairo day. Returns { credited, balance, reason? }. */
async function credit(env, userId, kind, ref, amount = DAILY[kind]) {
  if (!(kind in DAILY)) return { credited: false, reason: "unknown_kind" };
  const day = cairoDay();
  // Referrals are limited by the unique (kind, ref) index, not by a daily cap: an inviter may bring
  // several people in one day. Everything else is capped per Cairo day.
  if (kind !== "referral") {
    const used = await env.DB.prepare("SELECT COUNT(*) AS n FROM ledger WHERE user_id = ? AND kind = ? AND day = ?")
      .bind(userId, kind, day).first();
    if (used && used.n >= CAPS[kind]) return { credited: false, reason: "cap", balance: await balance(env, userId) };
  }
  try {
    await env.DB.prepare("INSERT INTO ledger (user_id, kind, amount, ref, day, created_at) VALUES (?,?,?,?,?,?)")
      .bind(userId, kind, amount, String(ref), day, Date.now()).run();
    return { credited: true, balance: await balance(env, userId) };
  } catch (e) {
    return { credited: false, reason: "duplicate", balance: await balance(env, userId) };
  }
}

/** POST /v1/credit  { userId, kind, ref } */
async function creditRequest(env, body) {
  const userId = String(body.userId || "").trim();
  const kind = String(body.kind || "").trim();
  const ref = String(body.ref || "").trim();
  if (!userId || !ref) return json({ error: "bad_request" }, 400);
  if (kind === "referral") return json({ error: "referral_is_paid_at_signup" }, 400);
  const out = await credit(env, userId, kind, ref);
  return json(out);
}

/** GET /v1/me?userId= */
async function me(env, url) {
  const userId = String(url.searchParams.get("userId") || "").trim();
  if (!userId) return json({ error: "bad_request" }, 400);
  const rows = await env.DB.prepare("SELECT kind, amount, day, created_at FROM ledger WHERE user_id = ? ORDER BY created_at DESC LIMIT 50")
    .bind(userId).all();
  return json({
    userId,
    balance: await balance(env, userId),
    adFreeUntil: await adFreeUntil(env, userId),
    plans: Object.entries(PLANS).map(([id, p]) => ({ id, days: p.days, points: p.points })),
    history: rows.results || [],
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/v1/health") return json({ ok: true, day: cairoDay() });
    if (request.method !== "POST" && !(request.method === "GET" && url.pathname === "/v1/me")) {
      return json({ error: "method" }, 405);
    }
    let body = {};
    if (request.method === "POST") {
      try { body = await request.json(); } catch { return json({ error: "bad_json" }, 400); }
    }
    switch (url.pathname) {
      case "/v1/user": return createUser(env, body);
      case "/v1/credit": return creditRequest(env, body);
      case "/v1/redeem": return redeem(env, body);
      case "/v1/me": return me(env, url);
      default: return json({ error: "not_found" }, 404);
    }
  },
};
