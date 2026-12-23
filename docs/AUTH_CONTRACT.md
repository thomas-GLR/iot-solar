# Authentication contract — iot-solar-api ↔ Android app

This document is the reference for any client of the API (the Android app first). It describes what the
API does, and what the client **must** do to follow current best practice (OAuth 2.0 Security BCP — RFC 9700,
RFC 6750, OWASP Mobile). Do not copy the old app behaviour: several parts of it no longer work (see the end).

## 1. Tokens

| | Access token | Refresh token |
|---|---|---|
| Format | JWT (HS256), opaque to the client: **never parse it** | Random opaque string (43 chars, base64url) |
| Lifetime | 15 min (`expiresIn`, seconds) | 30 days (`refreshExpiresIn`, seconds), and the session ends 90 days after the login at most |
| Use | `Authorization: Bearer <token>` on every call | Only in the body of `/auth/refresh` and `/auth/logout` |
| Reuse | Until it expires | **Single use.** Each refresh returns a new one; the old one is dead at once |

If an old refresh token is presented again, the API sees a possible theft and **revokes the whole session**
(the new refresh token too). The user then has to log in again.

## 2. Endpoints

All bodies are JSON (`Content-Type: application/json`). Errors always have this body:

```json
{ "status": 401, "error": "Unauthorized", "message": "human readable, in French" }
```

### `POST /auth/login` — public
Request `{"username": "...", "password": "..."}`

| Status | Meaning |
|---|---|
| 200 | `AuthResponse` (below) |
| 400 | Body invalid (blank field, too long) |
| 401 | Wrong username or password (same answer for both) |
| 429 | Too many failed attempts. Header `Retry-After: <seconds>`: show it, do not retry before |

`AuthResponse`:
```json
{
  "token": "<access token>",
  "refreshToken": "<refresh token>",
  "type": "Bearer",
  "expiresIn": 900,
  "refreshExpiresIn": 2592000,
  "username": "alice"
}
```

### `POST /auth/register` — public
Request `{"username": "...", "password": "..."}`. Username: 3–50 chars, `[A-Za-z0-9._-]`. Password: any non-empty value (1 character is enough), at most 72 bytes in UTF-8.

| Status | Meaning |
|---|---|
| 201 | `AuthResponse`. The new user only has `ROLE_NEW`: every data endpoint answers 403 until an admin promotes them |
| 400 | Validation error, `message` says which |
| 409 | Username already taken |
| 429 | Too many calls from this IP (`Retry-After`) |

### `POST /auth/refresh` — public
Request **a JSON object**: `{"refreshToken": "..."}`. A bare JSON string (`"abc..."`) is refused with 400.

| Status | Meaning |
|---|---|
| 200 | New `AuthResponse`: **store both tokens, replacing the old ones, in one atomic write** |
| 401 | Refresh token unknown, expired, revoked or reused: clear the tokens and go to the login screen |
| 429 | Too many calls (`Retry-After`) |

### `POST /auth/logout` — public (works with an expired access token)
Request `{"refreshToken": "..."}` → **204**, always (idempotent). Ends the session of this device.

### `POST /auth/logout-all` — needs `Authorization`
→ **204**. Ends every session of the user on every device; all access tokens stop working at once.

### `GET /users/me` — needs `Authorization`
→ `{"username": "alice", "roles": ["ROLE_USER"]}`. Use it to tell a `ROLE_NEW` user that their account
is waiting for validation, instead of guessing from a 403.

### `PUT /users/me/password` — needs `Authorization`
Request `{"currentPassword": "...", "newPassword": "..."}` (new password: any non-empty value, at most 72 bytes in UTF-8).

| Status | Meaning |
|---|---|
| 200 | `AuthResponse`: every other session is closed; **store these new tokens**, the old ones are dead |
| 400 | New password refused (`message`) |
| 403 | Current password wrong |
| 429 | Too many wrong current passwords (`Retry-After`) |

### SSE streams — `GET /temperatures/stream`, `GET /resistance/ack/stream`
Need `Authorization`. The server closes the stream after 10 minutes, **or when the access token expires**,
whichever comes first. On reconnect, a 401 means: refresh once, then reconnect with the new token.

## 3. Status codes on every protected endpoint

| Status | Header | Client action |
|---|---|---|
| 401 | `WWW-Authenticate: Bearer` or `Bearer error="invalid_token"` | Access token missing, expired or revoked: **refresh once**, replay the request once |
| 403 | — | Authenticated but missing the role. **Never refresh on 403** (it will not help) |

## 4. What the app must do

1. **One refresh at a time.** Guard the refresh with a single `Mutex` shared by every caller
   (OkHttp `Authenticator`, SSE reconnect, splash screen). Inside the lock, first compare the access token
   of the failed request with the stored one: if they differ, another caller already refreshed, so just
   retry with the stored token. Two parallel refreshes with the same refresh token look like a theft and
   end the session.
2. **Refresh on 401 only, once per request**, and never for calls to `/auth/**`.
3. **Store the new pair atomically** after each refresh, before using it. If the app crashes between the
   refresh and the write, the user has to log in again: acceptable, but never keep the old refresh token.
4. **On a 401 from `/auth/refresh`**: clear the tokens, cancel the streams, go to the login screen.
5. **Logout**: call `POST /auth/logout` with the refresh token (ignore network errors), then clear the tokens.
6. **Store tokens encrypted at rest**: DataStore + Tink/Android Keystore (or EncryptedSharedPreferences).
   Exclude them from backups (`android:allowBackup="false"` or `dataExtractionRules` / `fullBackupContent`).
7. **HTTPS only in release builds.** In production the API is reached only through a Cloudflare Tunnel
   (`https://<domain>`). Plain `http://` (e.g. `http://192.168.x.x:8080`) is only for the local development
   environment, so:
   - remove `android:usesCleartextTraffic="true"` from the main manifest; the main
     `res/xml/network_security_config.xml` has `<base-config cleartextTrafficPermitted="false">`;
   - allow cleartext **only in the debug build type**, with a separate `src/debug/res/xml/network_security_config.xml`
     (it overrides the main one in debug builds only), never in release;
   - in release builds, refuse an `http://` server URL in the settings screen.
8. **Never log** tokens, passwords or `Authorization` headers (OkHttp logging interceptor: redact
   `Authorization`, and no `BODY` level on `/auth/**` in release builds).
9. **Proactive refresh is optional**: `expiresIn` lets the app refresh a little before expiry, but it must
   still follow rules 1–3.
10. Handle **429** on login: show "try again in N minutes" from `Retry-After`.

## 5. Breaking changes compared to the previous API

- Access tokens now last 15 min (was 1 day), and refresh tokens are single use (they were reusable for 7 days).
- Tokens issued by the previous version are no longer accepted: users log in once after the update.
- An expired or invalid token now gives **401** (it gave 403, so the app's `Authenticator` never fired).
- `/auth/refresh` needs `{"refreshToken": "..."}`. The current app sends a bare string (`@Body refreshToken: String`), which is refused with 400.
- A refresh token can no longer be used as an access token, and the other way round.
- `PUT /users/me/password` now returns an `AuthResponse` (it returned an empty 200).
- `POST /auth/register` for an existing user now returns 409 (it was meant to be 400 but actually gave 500).
- `POST /admin/users/{id}/reset-password` now returns `{"temporaryPassword": "..."}` (it used to set an empty password).
- New endpoints: `/auth/logout`, `/auth/logout-all`, `GET /users/me`.
