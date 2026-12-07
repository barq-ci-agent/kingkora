/**
 * King Kora points - server-side scaffolding only.
 *
 * What this does: creates one account per device, and credits points for a daily open, a match
 * reminder, a completed rewarded ad, and a referral on the invited user's first signup.
 *
 * What this deliberately does NOT do: there is no redemption, no payout, no withdrawal and no
 * balance-to-money conversion anywhere in this Worker. Points are not cash and cannot become cash.
 * What they buy is a product decision that has not been made yet.
 *
 * Every credit is idempotent through a unique (user_id, kind, ref) key and capped per Cairo day,
 * so a replayed request cannot mint points.
 */

const DAILY = { daily_open: 10, match_reminder: 5, rewarded_ad: 15, referral: 300 };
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

async function balance(env, userId) {
  const row = await env.DB.prepare("SELECT COALESCE(SUM(amount),0) AS pts FROM ledger WHERE user_id = ?").bind(userId).first();
  return row ? row.pts : 0;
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
  const used = await env.DB.prepare("SELECT COUNT(*) AS n FROM ledger WHERE user_id = ? AND kind = ? AND day = ?")
    .bind(userId, kind, day).first();
  if (used && used.n >= CAPS[kind]) return { credited: false, reason: "cap", balance: await balance(env, userId) };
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
  return json({ userId, balance: await balance(env, userId), history: rows.results || [] });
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
      case "/v1/me": return me(env, url);
      default: return json({ error: "not_found" }, 404);
    }
  },
};
