# F29 design — Public signup

Status: `APPROVED` (2026-12-15, by owner: "Approve all" — D-1…D-10 as recommended, the two public routes, no automatic
sign-in, auth migration V4, auth-service as a new caller of `POST /internal/v1/players/members`, the copy table (20
strings + 2 mails; consent texts stay "PLACEHOLDER:"), login title "Host login" → "Sign in"; OD-40 a, OD-41 a, OD-42 b,
OD-43 a, OD-44 a, OD-45 b, OD-46 b)

Naming: the play event is a **game** (OD-22); "session" below means only the login (HTTP) session.

## 1. Summary

A person without an account creates one in two steps, both answered by auth-service (it owns accounts) through the
gateway, exactly like Password reset:

1. **Ask for a code** (`/signup`): the person types an email. The screen answer is always the same. If the email has no
   account, auth-service stores a pending signup (only a hash of the email and a BCrypt hash of an 8-digit code) and
   mails the code. If the email already has an account, nothing is created and the owner of that address gets a "you
   already have an account" mail instead. Over the per-email limit no mail is sent; the answer does not change.
2. **Finish** (`/signup/verify`): the person types the code, a display name, a password (twice in the form) and ticks
   the consent boxes. If the code is right, auth-service first asks player-service to create the member profile (the
   existing internal route), then creates the account and the consent records in one local transaction. The person
   then signs in normally (no automatic sign-in).

What this feature adds: one auth-service migration (`signup_request`, `consent_record`), two public routes, one new
caller of an existing internal route, a signup switch (on only in the `local` profile), a per-address limit on code
requests, two pages and their copy, two mail texts. It also changes two existing behaviours (owner decisions
2026-12-15): every member join starts `PENDING` except the game's own host (OD-42 = b, section 5.6), and every new
password needs at least 15 characters, in signup **and** in Password reset (OD-46 = b, section 5.2).

What it reuses: the Password reset code rules (8 digits, 10 minutes, 5 tries, 1 per minute and 3 per hour per
email, BCrypt-hashed, mails sent after commit on another thread), `PasswordRules` (minimum raised to 15), the mail
settings and Mailpit, the gateway rate limiter and body-size cap, `AuthPageShell`, `TextField`, `lib/passwordRules.ts`,
the member-profile route `POST /internal/v1/players/members` (idempotent by `user_id`).

### Now → after → trade-off

| Area | Now | After | Faster / slower / risk, and why |
|---|---|---|---|
| Getting an account | Only seeded accounts (`@faircourt.local`) | Anyone with an email, where the signup switch is on | New attack surface (enumeration, inbox flooding, code guessing, spam accounts); handled in section 8 |
| Member profile | Created at the first join, named after the email's part before `@` (My attendance D-1) | Created at signup with the name the person chose | One extra internal call at signup; the host no longer sees part of a stranger's email |
| Data stored about non-account emails | None | A SHA-256 of the email, deleted by an hourly cleanup once older than 24 h (D-2) | Needed for the per-email limit; also pruned at each code request |
| Staging | No signup | Signup switched off (no mail there; staging is fake data only) | — |
| Member join | Every member join starts `READY` (§11) | `PENDING` until the host approves, except the game's own host (OD-42 = b; deviation from §11, seeded members included) | One more tap for the host per member; closes the "make an account to skip approval" gap |
| New password minimum | 12 characters (Password reset) | 15 characters in signup and reset (OD-46 = b) | Stronger against guessing (NIST minimum for a password used alone); slightly longer to type; existing passwords unaffected |

## 2. Blueprint and other references

Precedence §0 → Part II (§11–17) → Part I. The blueprint excludes public signup from the MVP; the owner added it by the
roadmap order of 2026-12-10 (ROADMAP §4.1 step 4, backlog L-33) and created this feature on 2026-12-14.

- §7 (Access row): "Seeded host/regular accounts for closed pilot; individual guest cookie after check-in; server-side
  session cookies for accounts | Public session link grants public view only. Public account signup, email recovery and
  cross-device guest recovery come later."
- §7: "Store only necessary personal data; videos arrive much later behind explicit consent and a retention policy."
- §11 (Host): "Any signed-in account may create a session; the creator is its sole host." → OD-41.
- §11 (Regular player): "Signed-in, pilot-provisioned account with one player profile; joins a session once and reads
  only its own attendance/assignment. Public self-signup is out of MVP."
- §11: "Regulars enter as `READY`; guests enter as `PENDING` and the host approves them." → OD-42 (a self-signed-up
  account is not "pilot-provisioned"). Owner decided OD-42 = (b) on 2026-12-15: **this feature deviates from §11** —
  every member join starts `PENDING` except the game's own host (section 5.6).
- §12 `app_user` (`email` unique case-insensitive via `ux_user_email_ci`, `password_hash`) and `player_profile`
  (`user_id UNIQUE`, `kind MEMBER`, `display_name` 1–80, `current_band` nullable, `band_status` default
  `SELF_REPORTED`); auth V1 and player V1 keep these.
- §13 (`POST /auth/login` … row): "Pilot-provisioned account | Cookie-backed account session; `GET /me` returns account
  identity. Public signup is not available." This feature deliberately changes that row (owner roadmap order).
- §15: "Before wider public signup, add account verification/recovery and abuse controls; these are a rollout gate, not
  a dependency for a closed pilot." Verification = the emailed code before the account exists; recovery = Password
  reset (F21, done); abuse controls = section 8.
- §3 permission table: unchanged; signup grants nothing beyond "signed-in account".

Standards (quoted from the local research notes `docs/research_notes/Bảo mật và triển khai FairCourt/security_identity_otp.md`,
2026-12-10, which cite the primary pages; this session did not re-open the primary pages):

- NIST SP 800-63B Rev 4, sec. 3.1.1.2: single-factor passwords "a minimum of 15 characters in length"; verifiers SHOULD
  allow at least 64 characters, each Unicode code point counting as one; SHALL compare against a blocklist and SHALL
  tell the user why a password was rejected; no composition rules; no truncation. → OD-46.
- NIST SP 800-63B Rev 4, sec. 3.1.3.1: confirmation codes that validate an email address are not authentication and are
  allowed; sec. 3.1.3.2: at least six digits, 10 minutes, single use, rate-limited failures, and "generating a new
  secret SHALL NOT reset the failure count" (stated for authenticators; see section 8).
- OWASP Authentication Cheat Sheet: account creation must not say "This user ID is already in use"; same message, same
  status and similar processing time whether the account exists; email as username only "provided the email is
  verified during sign-up".
- OWASP Forgot Password Cheat Sheet: cited by the Password reset design (F21 §2); the research notes say it was not
  re-fetched on 2026-12-10, so its use here rests on F21.
- Account pre-hijacking: L-34 / research notes section 3–4 ("do not create a usable account row before the OTP is
  verified").

Law (research notes `vn_law_personal_data.md`, secondary sources; **not legal advice, not verified against the
official texts**): Law 91/2025/QH15 Art. 9 — consent voluntary, informed, specific, verifiable, separate per purpose,
no pre-ticked boxes; Decree 356/2025/ND-CP Art. 6 — consent through a website with a technical mechanism is allowed, the
controller must store proof and carries the burden of proof. Children: the notes cite only a rule about publishing a
child's private-life information (child aged 7 or older plus the legal representative); a general minimum age for
signup was **not found** → OD-43.

Architecture: AD-11 (auth owns `app_user`), AD-12 revised by OD-39 (own schema, own roles), AD-14 (gateway is the only
browser-facing part), AD-15 (internal routes, short timeouts, no automatic retry of writes), AD-16 (the owner of the
main record orchestrates, explicit failure handling). Security baseline (F27) §5.3 rate limits. Staging deployment
(F28) D-9 "no mail on staging" and "fake data only, never a real person".

## 3. API contract

All routes: JSON only, CSRF token required (gateway), body capped at 4 KB (`RequestBodyLimitFilter`),
`Cache-Control: no-store`, forwarded by the gateway to auth-service with no identity token (as Password reset). The
caller's identity is ignored: a guest cookie or a signed-in session neither helps nor blocks, and nothing in the request
can point at an existing account (AC-06).

### 3.1 `POST /api/v1/auth/signup/code` — ask for a code (NEW, approved 2026-12-15)

| Item | Value |
|---|---|
| Caller | anyone: anonymous, guest, member, host, other account — all treated the same |
| Identity source | none |
| Access check | signup switch on (D-9 / OD-44); gateway rate limits (D-5) |
| Request | `{"email": string}`; email rule D-8 |
| Response | `202` body `{}` — for a new email, an email with an account, an email over its limit, and when the mail server fails |
| Allowed response keys | none |
| Errors | 400 `VALIDATION_FAILED` (email breaks D-8; does not depend on whether it has an account) · 403 `CSRF_TOKEN_INVALID` · 404 `NOT_FOUND` when the switch is off (same for every email, no row, no mail) · 429 `TOO_MANY_REQUESTS` + `Retry-After` from the gateway per client address (depends only on the address) · 503 `SERVICE_UNAVAILABLE` |
| 409 case | none: the route never refuses because of state; a repeat inside the limit cancels the older code (section 5.1) |

### 3.2 `POST /api/v1/auth/signup` — finish (NEW, approved 2026-12-15)

| Item | Value |
|---|---|
| Caller | anyone, as above |
| Identity source | none (the proof is the emailed code) |
| Access check | signup switch on; gateway rate limits |
| Request | `{"email": string, "code": string, "password": string, "displayName": string, "consents": [{"purpose": "ACCOUNT" \| "PLAY", "textVersion": string}]}`; `code` exactly 8 ASCII digits; `password` 15 characters minimum, 72 bytes maximum, not the email, not in the common list (OD-46 = b); `displayName` trimmed, 1–80 code points, no control characters (same rule as guest and member names); `consents` must contain every required purpose of OD-45 exactly once with the current text version |
| Response | `201` body `{}`; no cookie, no session (D-6) |
| Allowed response keys | none |
| Errors | 400 `VALIDATION_FAILED` (malformed field, password rule, name rule, a required purpose missing or unknown) · **401 `UNAUTHENTICATED` with one identical body for: wrong code, expired, used, replaced, 5 wrong tries reached, no pending signup for the email, email already has an account** · 403 `CSRF_TOKEN_INVALID` · 404 `NOT_FOUND` switch off · **409 `STATE_CONFLICT`** when a consent `textVersion` is not the current one (the text changed while the page was open; nothing written, no try used) · 429 gateway · 503 player-service did not answer (nothing written in auth, code still usable) |

Check order (none of the steps before the code check depends on the email's state, so their answers reveal nothing):
switch → body shape → email rule → code format → password rule → name rule → consent purposes (400) → consent version
(409) → code (401) → profile (503) → account.

The 409 for an outdated consent text uses an existing code (`STATE_CONFLICT`); row counts in `app_user`,
`consent_record`, `signup_request.failed_attempts` and `player.player_profile` stay unchanged (test TC-16).

### 3.3 Internal route (EXISTING route, NEW caller — approved 2026-12-15, AD-15)

| Route | Owner | Callers today → after | Request → response | Failure path |
|---|---|---|---|---|
| `POST /internal/v1/players/members` | player-service | playmatch-service → **playmatch-service and auth-service** | `{userId, displayName}` → `200 {playerId, displayName}`; finds the `MEMBER` profile of `userId` or creates it (band `null`, `SELF_REPORTED`); idempotent through `user_id UNIQUE` | Connection refused, timeout (2 s connect / 5 s read, as the other internal clients) or 5xx → signup answers 503, nothing written in auth, the code stays usable; a 400 (cannot happen after auth's own name check) → 500 `INTERNAL_ERROR`, nothing written in auth |

No new internal route. auth-service gets a `RestClient` and one new setting `faircourt.services.player-url`
(default `http://player-service:8080`, as playmatch-service has it) — approved by the owner at Gate 1 (2026-12-15).

OD-40 = (a) (decided 2026-12-15): the route is used as it is, with `{userId, displayName}` only; no change to its
contract.

## 4. Data and transactions

New migration **auth `V4__public_signup.sql`** (new file; V1–V3 untouched). No player-service migration.

```text
signup_request
  id               uuid PK
  email_hash       char(64) NOT NULL        -- SHA-256 hex of the normalized email (D-2); the email itself is not stored
  code_hash        varchar(100) NULL        -- BCrypt of the 8-digit code; NULL when the email already had an account
  planned_user_id  uuid NULL                -- id the account will get; set once the code was verified (section 4.2)
  created_at       timestamptz NOT NULL
  expires_at       timestamptz NOT NULL     CHECK (expires_at > created_at)
  failed_attempts  smallint NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0)
  consumed_at      timestamptz NULL         -- used, cancelled by a newer request, dead after 5 wrong tries, or expired on use
  index (email_hash, created_at DESC); index (created_at)   -- limit lookups; 24-hour prune

consent_record
  id            uuid PK
  user_id       uuid NOT NULL REFERENCES app_user(id)
  purpose       varchar(20) NOT NULL CHECK (purpose IN ('ACCOUNT','PLAY'))   -- values follow OD-45
  text_version  varchar(40) NOT NULL
  accepted_at   timestamptz NOT NULL
  UNIQUE (user_id, purpose, text_version)
```

- `app_user` is unchanged (OD-42 = b needs no "created by signup" column: the rule depends only on the game's host).
- Grants: tables created by Flyway as `fc_auth_migrate` get the application role's rights through the default
  privileges in `postgres/init/02-service-roles.sh` (read in this design; the effect is checked by the ITs, which run
  as the application role).
- Schema boundary: `AuthSchemaIT` table list gets the two new tables; no SQL mentions another schema.

### 4.1 Ask for a code (one `@Transactional` method in `SignupService`)

1. Switch off → 404 (before any work).
2. Normalize the email (`strip`, lower case `Locale.ROOT`, as Password reset), validate D-8, compute `email_hash`.
3. **Always** generate a code (`SecureRandom`, 8 digits) and BCrypt it, whatever happens next (equal work).
4. Read `app_user` by `lower(email)` (the existing unique index).
5. Transaction: `pg_advisory_xact_lock` on a 64-bit value taken from `email_hash` (serializes two requests for the same
   email without needing a row to lock); delete every `signup_request` row older than 24 hours (D-2; the same rows are also deleted by an hourly cleanup once older than 24 h, `SignupRequestCleanup`, owner 2026-12-15); count this
   email's rows in the last hour and in the last 60 seconds; over a limit → commit and return (no row, no mail).
   Otherwise mark this email's open rows consumed (a newer code cancels the older ones) and insert the new row:
   `code_hash` = the hash for a new email, `NULL` for an email with an account. Both cases insert a row, so the
   existing-account mail counts against the same per-email limit (no inbox flooding of account owners either).
6. After commit, on the mail thread: new email → code mail; existing account → "already have an account" mail. A mail
   failure is logged by error type only (existing `ResetMailSender` behaviour) and does not change the answer.

### 4.2 Finish (orchestrated by auth-service, AD-16)

1. Switch, validation and consent checks (section 3.2 order). Nothing written so far.
2. **Always** BCrypt the new password, then read the newest open row of `email_hash` without a lock and compare the code
   with its `code_hash`, or with a dummy hash when there is no row or `code_hash` is `NULL` (equal work; comparison
   outside any lock, as the F21 review fix S4).
3. Short transaction A (row lock `FOR UPDATE` on that row, still open): expired → consume, 401. Wrong → `failed_attempts
   + 1`, at 5 consume, 401. Right → set `planned_user_id` to a new `UUID.randomUUID()` if it is still `NULL`, commit.
   (No row, `NULL` code hash, or the row was consumed meanwhile → 401.)
4. Call player-service `POST /internal/v1/players/members {planned_user_id, displayName}`. Failure → 503; the row is
   still open, so the person presses the button again; the retry reuses `planned_user_id`, and the idempotent route
   returns the same profile if the first call did create it although its answer was lost.
5. Transaction B (lock the same row `FOR UPDATE`; still open and not expired, else 401): insert `app_user` (`id =
   planned_user_id`, the normalized email, the password hash from step 2, `password_changed_at = now`), insert one
   `consent_record` per purpose (`accepted_at = now`), consume every open row of this `email_hash`. Commit → 201.
6. A unique-index violation on `ux_user_email_ci` in B (the email got an account by another path between step 3 and
   B, e.g. the demo seeder or later Google sign-in) rolls back B → 401 like every other refusal.

**Failure paths and compensation (AD-16):**

| Failure | State afterwards | Compensation |
|---|---|---|
| player-service down / timeout in step 4 | no account, no consent row; row open with `planned_user_id`; maybe a profile with that id (answer lost) | none needed: the retry reuses the id and the profile; tested (TC-12) |
| Transaction B refused after the profile exists (row expired during the call, two-tab race lost, email taken by another path) | a `MEMBER` profile whose `user_id` never gets an account (an "orphan": display name only, no band, no attendance; nobody can sign in as it) | one warning log line `signup.orphan_profile userId=<id>` (no name, no email); removal by hand until a cleanup exists (proposed backlog item, not built here — D-3). Tested (TC-13) |
| auth DB down in B | as the previous row | same |
| Two parallel finishes with the same code (two tabs) | exactly one account: both lock the same row; the second sees it consumed → 401; both used the same `planned_user_id`, so there is one profile | none; tested (TC-11) |

Why this order (D-3): the account is the thing that grants access, so it is written last, only after everything else
worked; a failure before it leaves no account behind, and no code path ever has to delete an account.

## 5. Domain rules

### 5.1 Codes and limits (reused from Password reset, D-4)

- 8 digits from `SecureRandom`, valid 10 minutes, single use, 5 wrong tries, BCrypt-hashed, newest request cancels
  older open codes.
- Per email (in the database, survives restarts): 1 request per 60 seconds, 3 per hour, counting rows for new and
  existing emails alike. Over the limit: same `202`, no row, no mail.
- Guessing bound: 5 tries × 3 codes per hour = at most 15 guesses per hour per email against 10^8 values.

### 5.2 Password (OD-46)

Decided 2026-12-15 (OD-46 = b): every **new** password needs at least **15 characters**, in signup and in Password
reset (NIST SP 800-63B Rev 4 sec. 3.1.1.2, per the research notes). The 72-byte BCrypt cap stays (refused, never cut).
Existing passwords keep working: login (`AccountVerifyService`) does not apply `PasswordRules`, and seeded accounts are
written by the seeders, not through the rules.

Server: `PasswordRules.validate(email, password)` (shared). Form: `lib/passwordRules.ts`. Planned changes to the
Password reset feature's files (owner-approved as part of this Gate 1):

| File | Change |
|---|---|
| `auth-service/.../passwordreset/PasswordRules.java` | `MIN_LENGTH` 12 → 15; Javadoc "12 to 72 bytes" → "15 characters to 72 bytes" |
| `auth-service/src/test/.../PasswordRulesTest.java` | `aTwelveCharacterPassphraseIsAccepted` (uses the 12-character `abcdefghijk1`) and `shorterThanTwelveCharactersIsRefused` become 15-character boundary tests (14 refused, 15 accepted) |
| `auth-service/src/test/.../PasswordResetIT.java` | check every new password used there is ≥ 15 characters (`NEW_PASSWORD` "a brand new passphrase" is 22); adjust any shorter one |
| `frontend/src/lib/passwordRules.ts` | `MIN_PASSWORD_LENGTH` 12 → 15 (comment "design D-4" gains this design's reference) |
| `frontend/src/copy/en.ts` | `reset.tooShort` "Use at least 12 characters." → "Use at least 15 characters." (one string, used by both reset and signup) |
| `API Document/backend.md` / `frontend.md` | any mention of the 12-character minimum (none found by a search for "12 characters" on 2026-12-15; re-checked at implementation) |

Side effect: the common-password list entries shorter than 15 characters can no longer be reached (the length rule
refuses them first); they stay, harmless. The demo password `FairCourtDemo!1` (15 characters) is already in that list.

### 5.3 Display name and profile (OD-40)

Decided 2026-12-15 (OD-40 = a): display name only; the profile is `MEMBER`, `current_band = NULL`, `band_status =
SELF_REPORTED`, exactly what the first member join creates today; the first band is set by a host with the existing Host
skill assessment. Name rule identical to `MemberProfileService.cleanName` (trimmed, 1–80 code points, no control
characters); auth checks it first so a bad name never uses a try or calls player-service.

### 5.4 Signup switch (OD-44)

Decided 2026-12-15 (OD-44 = a, D-9): `faircourt.signup.enabled` (auth-service), default `false` in `application.yaml`, `true` in
`application-local.yaml`; the staging profile leaves it `false`. Off → both routes 404 before any work. No new
environment variable and no `.env.example` change. The frontend always shows the "Create an account" link; when the
server answers 404 the page says signup is not open (one new string). A later production launch (L-36) turns it on
explicitly, after Legal readiness. No age question is asked (OD-43 = a, decided 2026-12-15): signup stays off on every
server until Legal readiness (L-35) decides the age rule.

### 5.5 Consent (owner 2026-12-14; OD-45 = b, decided 2026-12-15)

- Two purposes, both required: `ACCOUNT` (email for sign-in, codes and security mails) and `PLAY` (name and the
  host-recorded level shown to the hosts of joined games). One checkbox per purpose, none pre-ticked, both needed to
  create the account (server check, 400).
- Wording is a **placeholder for lawyer review**; final wording comes with Legal readiness (L-35). Each purpose's text
  has a version id (recommended format `<purpose>-draft-<yyyy-mm-dd>`, e.g. `ACCOUNT-draft-2026-12-15`).
- The current version ids are constants in auth-service (`ConsentTexts`) and in `copy/en.ts` next to the texts. The
  browser sends the version it showed; the server stores it only if it is the current one (409 otherwise). The text of
  each version is kept in git history (`copy/en.ts`), so the record "user X accepted `ACCOUNT-draft-2026-12-15` at
  time T" can be matched to the exact words. A unit test on each side pins the version strings so a text change without
  a version change fails a review checklist item (cross-language check cannot be automatic without a new route; D-7).
- Stored: `user_id`, `purpose`, `text_version`, `accepted_at`. Not stored: IP address, user agent (more personal data
  for little extra proof; a lawyer may ask for more in L-35).
- Withdrawing consent, account deletion and a privacy-policy page are out of scope (L-35 / later).

### 5.6 Member join (OD-42 = b, decided 2026-12-15) — deliberate deviation from §11

Today every member join starts `READY` (§11: "Regulars enter as `READY`; guests enter as `PENDING` and the host
approves them"). With public signup a stranger could skip the host approval that guests get by making an account.

Decided: **every member join starts `PENDING`, except when the joining account is the game's own host
(`game.host_user_id`), which starts `READY`.** The host approves with the existing Approve button or rejects (Pending →
Left) as for guests (Attendance management). This **deviates from §11** on purpose; the owner accepted that it also
applies to seeded member accounts that join through the app. Seeded attendance rows written directly by the demo
seeder are not joins and stay `READY`, so the §0 demo data are unchanged.

Change (playmatch-service only, no migration, no new route, no new copy expected):

- `attendance/MemberAttendanceService`: the insert's state becomes `PENDING`, or `READY` when the caller's `userId` (from
  the gateway's request, already in `MemberAttendanceRequest`) equals the locked game row's `host_user_id`; the game row
  is already read `FOR SHARE` in the same transaction.
- Unchanged: one row per `(game_id, player_id)`; a repeat join returns the existing state (`PENDING` stays `PENDING`); a
  `LEFT` member (also after a Reject) cannot join again ("You were removed from this game.", My attendance D-4).
- Frontend: My game already renders `PENDING` (`StateCard`, `myGame.pendingBody` "The host will confirm you. Keep your
  phone handy."); the host board already shows Approve / Reject for any `PENDING` row. Both are re-checked at
  implementation; if member rows need different handling or copy, that is a stop-and-ask point.
- Tests: playmatch member-join ITs that expect `READY` are updated; new cases: non-host member → `PENDING`, host of the
  game → `READY`, approve → `READY`, a pending member is not in the suggestion pool (existing rule: only `READY`).

### 5.7 Hosting (OD-41)

Decided 2026-12-15 (OD-41 = a): unchanged, §11 — any signed-in account, including a new one, may create a game. No
code change.

## 6. Backend components

| File | Service | New / changed | Pattern | Notes |
|---|---|---|---|---|
| `db/migration/V4__public_signup.sql` | auth | new | Flyway | section 4 |
| `signup/SignupController` | auth | new | thin controller | two public routes, `no-store` |
| `signup/SignupService` | auth | new | command service | sections 4.1, 4.2; `Clock`, `TransactionTemplate`, `JdbcClient` like `PasswordResetService` |
| `signup/RequestSignupCodeRequest`, `signup/CompleteSignupRequest`, `signup/ConsentAcceptance` | auth | new | request records | |
| `signup/ConsentPurpose` (enum), `signup/ConsentTexts` | auth | new | enum + constants | purposes and current versions (OD-45) |
| `signup/EmailRules` | auth | new | pure helper + unit test | D-8 |
| `signup/SignupMailSender` (or `ResetMailSender` widened; internal naming, decided in `implement.md`) | auth | new / changed | mail after commit, own thread | two new texts (section 7 copy) |
| `signup/PlayerClient` | auth | new | `RestClient`, 2 s / 5 s | the only caller of player-service from auth |
| `signup/SignupProperties` | auth | new | `@ConfigurationProperties("faircourt.signup")` | `enabled` |
| `security/SecurityConfig` | auth | changed | | permit `POST /api/v1/auth/signup/code`, `POST /api/v1/auth/signup` |
| `application.yaml`, `application-local.yaml` | auth | changed | | `faircourt.signup.enabled` (false / true), `faircourt.services.player-url` |
| `passwordreset/PasswordRules` + `PasswordRulesTest`, `PasswordResetIT` (if needed) | auth | changed | | minimum 15 (section 5.2, OD-46 = b) |
| `routing/GatewayRouteTable` | gateway | changed | | two PUBLIC POST routes to auth-service |
| `frontend/src/lib/passwordRules.ts`, `copy/en.ts` `reset.tooShort` | frontend | changed | | minimum 15 (section 5.2) |
| `ratelimit/RateLimitFilter`, `RateLimitProperties`, `application.yaml` | gateway | changed | | add both paths to the `auth` group; new group `signup-code` (D-5) |
| gateway body-limit registration (`RequestBodyLimitFilter` paths) | gateway | changed | | both paths |
| `attendance/MemberAttendanceService` and member-join ITs | playmatch | changed | | first state `PENDING` except the game's host (section 5.6, OD-42 = b) |
| Tests | all | new / changed | | section 9 |
| `API Document/backend.md`, `API Document/frontend.md` | docs | changed | | routes, codes, pages |

No new dependency (JDK `MessageDigest`, `SecureRandom`; Spring `RestClient`, `JavaMailSender`, `JdbcClient` are already
used in the repo).

## 7. Frontend

- Routes (NEW, approved 2026-12-15): `/signup` (ask for a code) and `/signup/verify` (finish). Email passed from the first to
  the second page in router state, never in the URL (as Password reset). Opening `/signup/verify` directly shows an
  email field too.
- Files: `features/signup/SignupPage.tsx`, `features/signup/SignupVerifyPage.tsx`, `features/signup/ConsentChecks.tsx`
  (only if the verify page gets too long; internal), `api/signup.ts` (`requestSignupCode`, `completeSignup`), route
  entries in `routes/AppRoutes.tsx`, a "Create an account" link on `features/login/LoginPage.tsx`, copy in `copy/en.ts`.
- Reused: `AuthPageShell`, `TextField`, `Button`, `ErrorBanner`, `useMutation`, `lib/passwordRules.ts`.
- States: both forms `idle / saving / success / error`. Verify page error mapping: 400 → the field message (password:
  the server-only common list gives "Choose a less common password."), 401 → "The code is wrong or has expired.", 404 →
  signup not open, 409 → "The text you agreed to has changed. Reload the page and try again.", 429 → the existing
  "Too many requests. Wait a moment and try again.", 503 / other → `ErrorBanner` with Try again. Buttons disabled while
  saving; passwords cleared after any error.
- Form details: email `type="email" autocomplete="email"`; code `inputmode="numeric" autocomplete="one-time-code"`;
  passwords `autocomplete="new-password"`, paste allowed (NIST SHOULD); display name `autocomplete="nickname"`;
  checkboxes are real `<input type="checkbox">` with `<label>`, unticked at load, ≥ 44 px targets.
- Layout: one column, `AuthPageShell` width, at 320–767 px and 768 px+ the same single card (as the reset pages).

### Copy

All rows were NEW (none exists in the blueprint; signup is outside it) and were **approved by the owner on 2026-12-15**
(Gate 1). Rows marked PLACEHOLDER are for lawyer review in Legal readiness (L-35).

| Key | Text | Source | Approved |
|---|---|---|---|
| `login.createAccount` | Create an account | NEW | yes (2026-12-15) |
| `login.title` (changed) | Sign in (was "Host login") | NEW (D-10 = a) | yes (2026-12-15) |
| `signup.title` | Create your account | NEW | yes (2026-12-15) |
| `signup.submit` | Send code | NEW (same text as `forgot.submit`) | yes (2026-12-15) |
| `signup.sent` | Check your email. If this address can be used for a new account, the mail has a code that is valid for 10 minutes. | NEW | yes (2026-12-15) |
| `signup.haveCode` | I have a code | NEW (same text as `forgot.haveCode`) | yes (2026-12-15) |
| `signup.closed` | Creating an account is not open yet. | NEW | yes (2026-12-15) |
| `signup.invalidEmail` | Enter a valid email address. | NEW | yes (2026-12-15, owner, Gate 3 review) |
| `signupVerify.title` | Finish your account | NEW | yes (2026-12-15) |
| `signupVerify.displayName` | Your name | NEW (same text as `join.nameLabel`) | yes (2026-12-15) |
| `signupVerify.displayNameHelp` | Hosts of the games you join see this name. | NEW | yes (2026-12-15) |
| `signupVerify.nameRequired` | Enter your name. | NEW | yes (2026-12-15) |
| `signupVerify.nameTooLong` | Use at most 80 characters. | NEW | yes (2026-12-15) |
| `signupVerify.nameInvalid` | Use letters, numbers and spaces in your name. | NEW | yes (2026-12-15, owner, Gate 3 review) |
| `signupVerify.password` | Password | reuses `login.password` | yes (existing) |
| `signupVerify.repeat` | Repeat password | NEW | yes (2026-12-15) |
| `signupVerify.consentTitle` | Your data | NEW | yes (2026-12-15) |
| `signupVerify.consentAccount` | PLACEHOLDER: I agree that FairCourt uses my email address to create and protect my account (sign-in, codes and security mails). | NEW, placeholder | yes (2026-12-15) |
| `signupVerify.consentPlay` | PLACEHOLDER: I agree that FairCourt shows my name, and the playing level that hosts record for me, to the hosts of the games I join, so they can form fair matches. | NEW, placeholder | yes (2026-12-15) |
| `signupVerify.consentRequired` | Tick both boxes to create your account. | NEW (wording follows OD-45) | yes (2026-12-15) |
| `signupVerify.consentChanged` | The text you agreed to has changed. Reload the page and try again. | NEW | yes (2026-12-15) |
| `signupVerify.submit` | Create account | NEW | yes (2026-12-15) |
| `signupVerify.saving` | Creating account… | NEW | yes (2026-12-15) |
| `signupVerify.success` | Your account is ready. Sign in with your email and password. | NEW | yes (2026-12-15) |
| (reused) | Code / The code is wrong or has expired. / The two passwords are different. / Use at most 72 characters. / Choose a less common password. / Sign in / Too many requests. Wait a moment and try again. | existing `reset.*`, `login.submit`, Security baseline 429 line | yes (existing) |
| `reset.tooShort` (changed) | Use at least 15 characters. (was "Use at least 12 characters.") | OD-46 = b; used by reset and signup | yes (2026-12-15) |

Mail texts (plain text, no links, never a password; NEW, approved by the owner 2026-12-15):

| Mail | Subject | Body |
|---|---|---|
| Code | Your FairCourt code | Your FairCourt code to create an account is {code}. It is valid for 10 minutes. If you did not ask for it, ignore this mail. |
| Already have an account | Your FairCourt account | Someone asked to create a FairCourt account with this email address, but you already have one. Sign in with your password, or choose "Forgot password?" on the sign-in page. If this was not you, ignore this mail. |

The `PLACEHOLDER:` prefix is shown on screen while the wording is a draft (recommended, so nobody mistakes it for final
text); it is removed in Legal readiness together with a new version id.

## 8. Security and privacy checklist

- [ ] **Enumeration:** both routes give one answer per outcome class regardless of account existence: `202 {}` for every
  code request; one `401` body for every bad finish including "already has an account"; 400/409 checks never look at
  the email's state; 429 depends only on the client address. Equal work: BCrypt of a code on every request; BCrypt of
  the password and one code comparison (real or dummy) on every finish; mails sent after commit on another thread so
  mail-server time never shows in the response (OWASP Authentication Cheat Sheet). Residual: small query-count
  differences (as F21 review S5, accepted there).
- [ ] **Inbox flooding:** 1 per minute and 3 per hour per email, counted for new and existing emails alike; plus the
  per-address limits (D-5). Residual: up to 3 mails per hour to one email address, from any number of sources.
- [ ] **Using the app as a mail cannon:** the per-address code limit (D-5) bounds one source; many sources are only
  bounded per target email. A global hourly mail cap is deferred to the production launch with the mail provider
  (L-36), because it lets one attacker block everyone's signup.
- [ ] **Code guessing:** 8 digits, 5 tries per code, 3 codes per hour → ≤ 15 guesses per hour per email; parallel wrong
  guesses serialized by the row lock (TC-10). NIST's "a new secret SHALL NOT reset the failure count" (stated for
  authenticators; an email confirmation code is not one per sec. 3.1.3.1) is met in effect by the hourly code cap; a
  per-email failure counter across codes is not added (D-4).
- [ ] **Timing:** as "Enumeration"; ITs compare rough timings (as F21 TC-01; not a proof).
- [ ] **Account pre-hijacking:** no `app_user` row exists before the emailed code is verified, so nobody can create an
  account on someone else's address; a pending signup grants nothing and is replaced by the address owner's own request.
  Future Google sign-in keys on `sub` and never merges by email (L-34). Residual: an attacker who knows an address can
  keep its signup from finishing for up to an hour (burn 3 codes × 5 tries), the same accepted risk as F21 S2.
- [ ] **Race of two signups for one email:** the advisory lock serializes code requests per email; transaction B locks
  the row and the unique index `ux_user_email_ci` is the backstop → exactly one account (TC-11).
- [ ] **Existing accounts untouched:** no signup path updates `app_user`; an existing email only receives a mail.
- [ ] **Secrets:** code and password never logged, returned, put in a URL or a mail subject; only BCrypt hashes stored;
  email stored for non-accounts only as a SHA-256 for ≤ 24 h (D-2); log scan test (TC-15).
- [ ] **Identity:** routes ignore the caller's identity; no client-sent id is trusted; the new user id is generated by
  the server (§12).
- [ ] **CSRF on, no CORS change, JSON only, 4 KB body cap, `no-store`.**
- [ ] **Abuse by new accounts:** joining games: every non-host member join now waits for host approval (OD-42 = b); hosting games stays open to any account (OD-41 = a); both decided by the owner; CAPTCHA is out of scope (L-11).
- [ ] **Personal data minimum (§7):** email, password hash, display name, consent records; no IP, user agent or birth
  date stored.
- [ ] **Signup off by default** outside the local profile, so staging (fake data only, no mail) and any server before
  Legal readiness cannot take real sign-ups.

## 9. Test plan

Full Given / When / Then cases with oracles come at Gate 2 in `implement.md`.

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | New email vs existing email vs throttled email → identical status and body; new gets the code mail, existing gets the "already have an account" mail, throttled gets none; rough timing alike | auth IT + test mail sink |
| TC-02 | AC-02 | Right code, valid password, name, consents → 201; one `app_user`, one `MEMBER` profile with that name and `user_id`, consent rows; login through the gateway works | auth IT (player stub) + live check |
| TC-03 | AC-03 | Before the finish: no `app_user` row for the email | auth IT |
| TC-04 | AC-03 | Wrong / expired (clock) / used / replaced / no pending / existing-account email → identical 401 body; 5 wrong → dead, right code afterwards → 401 | auth IT |
| TC-05 | AC-04 | 2nd request within 60 s and 4th within an hour → 202, no row, no mail; allowed again after the window | auth IT |
| TC-06 | AC-04 | Per-address group: the 11th code request from one address in the window → 429 + `Retry-After`; another address still 202 | gateway IT |
| TC-07 | AC-05 | Missing purpose → 400; outdated version → 409, row counts unchanged; stored rows show purpose, version, time | auth IT |
| TC-08 | AC-06 | Route table and access matrix rows for both routes and every caller kind; signed-in caller finishing a signup for its own email → 401, its account unchanged | `GatewayAccessMatrixIT`, `AuthServiceAccessIT`, auth IT |
| TC-09 | AC-07 | Password rule boundaries: 14 characters refused, 15 accepted, 72 bytes accepted, 73 refused (OD-46 = b; also in Password reset), equal to email, common list → 400, code try not used | unit + IT |
| TC-10 | AC-03 | 24 parallel wrong guesses → exactly 5 recorded, code dead | auth IT |
| TC-11 | AC-10 | Two parallel finishes with the same code → one 201, one 401; one account, one profile | auth IT |
| TC-12 | AC-10 | Player stub down / slow → 503; no account, no consent row; retry after the stub is back → 201 with the same `planned_user_id` | auth IT |
| TC-13 | AC-10 | Code expires during the profile call → 401; no account; warning line with the user id only | auth IT (clock) |
| TC-14 | AC-09 | Switch off → both routes 404, no row, no mail; switch default false outside `local` | auth IT + config test |
| TC-15 | AC-05 | Log capture over the whole flow: no code, password, email; `code_hash` is not the code; `email_hash` is not the email | auth IT |
| TC-16 | AC-05 | 409 row-count check (see 3.2) | auth IT |
| TC-17 | AC-01 | CRLF in the email cannot reach mail headers (as F21) | unit / IT |
| TC-18 | AC-07, AC-08 | Pages at 320 / 375 / 1280 px, errors, success, checkboxes unticked at load | visual (owner) |
| TC-19 | AC-11 | Member join by a non-host → `PENDING`; host joining own game → `READY`; approve works; existing member-join tests that expect `READY` updated | playmatch IT |
| TC-20 | — | Schema boundary (`AuthSchemaIT` lists the new tables), pipeline green | IT + pipeline |

## 10. Open decisions and assumptions

### Design decisions (this feature only) — all approved as recommended by the owner on 2026-12-15

| ID | Question | Options | Recommendation / decision |
|---|---|---|---|
| D-1 | Routes | (a) `POST /api/v1/auth/signup/code` + `POST /api/v1/auth/signup` · (b) one route with a `step` field | **(a)**: mirrors `/auth/password/forgot` + `/reset`; each route does one thing and has its own rate-limit row |
| D-2 | How the pending signup remembers the email | (a) SHA-256 of the normalized email, rows pruned after 24 h at each code request · (b) plain email, pruned the same way · (c) HMAC with a new secret | **(a)**: the email is never needed again (the finish request brings it), so storing it in clear only adds data about people who may never become users. Honest limit: someone with database access and a guessed address can confirm it asked for a signup in the last 24 h; (c) closes that but adds a secret to manage |
| D-3 | Order of the cross-service write | (a) profile first (idempotent, planned id kept on the row), then account + consents in one local transaction · (b) account first, then profile; on failure delete the account and reopen the code · (c) call player-service inside the account transaction | **(a)**: nothing that grants access exists until everything else worked, and no code path deletes accounts. Cost: rare orphan profiles (name only) when the last step is refused; logged, removed by hand; a cleanup is proposed as a later backlog item if they appear. (b) briefly creates a usable account that may vanish; (c) holds a database connection and lock during a network call |
| D-4 | Code rules and limits | (a) reuse Password reset exactly (8 digits, 10 min, 5 tries, 1/min, 3/h per email) · (b) add a per-email failure counter across codes (NIST "new secret does not reset the count") | **(a)**: the hourly cap already bounds guesses to 15/h; (b) adds a table column and a second lockout path for little gain |
| D-5 | Per-address limit for code requests | (a) both paths join the existing `auth` group (10/min) and code requests also get a new group `signup-code`: 10 per hour per address (config values) · (b) only the existing `auth` group | **(a)**: 10/min alone lets one address trigger 600 mails an hour to different inboxes; 10/hour is enough for a household behind one address. One new config row |
| D-6 | Sign in automatically after signup | (a) no, the person signs in on the login page · (b) yes | **(a)**: same as Password reset; the login (session id change, throttle, CSRF refresh) stays in one place, the gateway |
| D-7 | Where consent texts and versions live | (a) texts in `copy/en.ts`, version ids as constants in both `copy/en.ts` and auth-service; server stores only matching versions (409 otherwise); git history is the text archive · (b) a new public route serving the texts from the server | **(a)**: no new route; the risk "text changed without a new version id" is a review checklist item |
| D-8 | Email rule for a new account | (a) own rule: 3–254 characters after trimming, exactly one `@`, non-empty parts, a dot in the domain part, no whitespace or control characters · (b) Bean Validation `@Email` | **(a)**: the exact behaviour of `@Email` was not checked (not verified) and CR/LF must be refused for mail-header safety; an own rule is small and unit-tested |
| D-9 | Form of the signup switch (OD-44 = a) | (a) property `faircourt.signup.enabled`, `false` by default, `true` in `application-local.yaml` · (b) environment variable `SIGNUP_ENABLED` in `.env.example` | **(a)**: no new environment variable; safe default everywhere except the local demo |
| D-10 | Login page title "Host login" now that players sign in too | (a) "Sign in" · (b) keep "Host login" | **(a)**: a new account is usually a player; one changed string (home page button text is not changed) |

### Product questions → ROADMAP §5 (all decided by the owner on 2026-12-15)

| ID | Question | Options | Recommendation / decision |
|---|---|---|---|
| OD-40 | What does a new account's player profile hold, and who sets the first level? | (a) display name only, no level until a host sets it (as members today) · (b) display name plus the four self-check questions (provisional level, as guests) · (c) nothing at signup; profile at first join, named after the email before `@` (today) | **DECIDED 2026-12-15: (a)** (owner) |
| OD-41 | Can a new account host games straight away? | (a) yes, §11 unchanged · (b) only accounts the owner marks as hosts · (c) yes, with a cap on open games per account | **DECIDED 2026-12-15: (a)** (owner) |
| OD-42 | How does a self-signed-up account enter a game it joins? | (a) `READY` at once, as §11 regulars · (b) every member join starts `PENDING` except the game's own host · (c) only self-signed-up accounts start `PENDING` | **DECIDED 2026-12-15: (b)** (owner) |
| OD-43 | Minimum age at signup (legal threshold not verified) | (a) no age question now; signup stays off on every server until Legal readiness decides · (b) required "I am N or older" box now, N chosen by the owner · (c) ask the date of birth | **DECIDED 2026-12-15: (a)** (owner) |
| OD-44 | Is signup switched by a setting? | (a) yes, on only in the local profile, off by default elsewhere (staging) · (b) no setting; on staging codes simply never arrive | **DECIDED 2026-12-15: (a)** (owner) |
| OD-45 | Which consent purposes are recorded? | (a) one combined consent · (b) two required purposes: account (email) and play (name and host-recorded level shown to hosts) · (c) (b) plus an optional purpose for future notice mails | **DECIDED 2026-12-15: (b)** (owner) |
| OD-46 | Password minimum length: the owner asked for both "NIST SP 800-63B Rev 4" (15 characters for a password used alone) and "reuse the Password reset rules" (12) | (a) keep 12 everywhere · (b) 15 for new passwords in signup and reset, keep the 72-byte cap · (c) 15 and lift the 72-byte cap by pre-hashing (changes the password encoder) | **DECIDED 2026-12-15: (b)** (owner) |

Assumptions (stop and ask if wrong): Mailpit and the mail settings of F21 are enough for local signup; seeded accounts
are unchanged; the staging profile keeps the switch off; no player-service migration is needed for OD-40 = (a).

## 11. Out of scope

- Sign in with Google → L-34; phone OTP → L-38; Find a game for signed-in players → L-30.
- Privacy policy, terms, final consent wording, consent withdrawal, account deletion, data export, age rules → L-35.
- Email change, MFA, CAPTCHA, other abuse controls beyond section 8 → L-11.
- Real SMTP, SPF / DKIM / DMARC, global mail cap, signup switched on in production → L-36.
- Profile editing (name change) and a cleanup job for orphan profiles → later (proposed, not added).
- Home page "Host login" button text → unchanged.
