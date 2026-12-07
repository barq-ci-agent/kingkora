-- King Kora points scaffolding. Credits only: there is no redemption, payout or withdrawal table,
-- because points do not convert to cash. What they buy is decided later, by the owner.
CREATE TABLE IF NOT EXISTS users (
  id            TEXT PRIMARY KEY,          -- server-generated
  device_id     TEXT NOT NULL UNIQUE,      -- one account per device until real sign-in exists
  referral_code TEXT NOT NULL UNIQUE,      -- what the user shares
  referred_by   TEXT,                      -- users.id of the inviter, set once at signup
  created_at    INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS ledger (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id    TEXT NOT NULL,
  kind       TEXT NOT NULL,                -- daily_open | match_reminder | rewarded_ad | referral
  amount     INTEGER NOT NULL CHECK (amount > 0),
  ref        TEXT NOT NULL,                -- idempotency key: date, fixture id, ad nonce, new user id
  day        TEXT NOT NULL,                -- Cairo day, YYYY-MM-DD, for daily caps
  created_at INTEGER NOT NULL,
  UNIQUE (user_id, kind, ref)              -- the same event can never credit twice
);

CREATE INDEX IF NOT EXISTS ledger_user ON ledger (user_id, created_at);
CREATE INDEX IF NOT EXISTS ledger_day ON ledger (user_id, kind, day);

-- Referral pays the inviter once per invited user, and only when that user is new.
CREATE UNIQUE INDEX IF NOT EXISTS ledger_referral_once ON ledger (kind, ref) WHERE kind = 'referral';
