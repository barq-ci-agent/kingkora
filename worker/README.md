# King Kora points — server scaffolding

Credits only. No redemption, payout or withdrawal path exists in this Worker or its schema:
points are not cash and cannot be turned into cash. What they buy is still the owner's decision.

## Endpoints
- `POST /v1/user` `{deviceId, referralCode?}` → `{userId, referralCode, balance}`. One account per device.
- `POST /v1/credit` `{userId, kind, ref}` → `{credited, balance, reason?}`. `kind` is one of
  `daily_open` (10/day), `match_reminder` (5, max 10/day), `rewarded_ad` (15, max 10/day).
  `ref` is the idempotency key: the Cairo date, the fixture id, or the ad nonce.
- `GET /v1/me?userId=` → `{balance, history[]}`.
- `GET /v1/health`.

`referral` (300) is paid to the inviter inside `POST /v1/user`, once per invited user, keyed on the
new user's id, so it can never pay twice.

## Deploy
```
wrangler d1 create kingkora-points          # put the id in wrangler.toml
wrangler d1 execute kingkora-points --file schema.sql --remote
wrangler deploy
```
