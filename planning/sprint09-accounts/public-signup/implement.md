# F29 implementation — Public signup

Design: [design.md](design.md), `APPROVED` by the owner 2026-12-15 (Gate 1: D-1…D-10; OD-40 a, OD-41 a, OD-42 b, OD-43 a,
OD-44 a, OD-45 b, OD-46 b).

Status of this document: **Gate 2 plan approved by the owner 2026-12-15**; build done, review round 1 fixes applied 2026-12-15 (see "Review fixes"). Results are recorded under "Commands executed" and "Acceptance evidence".

Branch: `feature/public-signup`. Model for the build loop: Sonnet 5.5 (implementation and tests), review on Opus 5.5.

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

Order rule: backend first (auth-service, then playmatch-service, then gateway), then the frontend, then live checks and
docs. Each group ends with its own tests green before the next group starts. T16 keeps its ID (added at Gate 1) but runs
in group A, right after T03.

Validator commands (real commands from `CLAUDE.md` and `scripts/precommit.sh`; WSL machine, stack up):

| Name | Command |
|---|---|
| `BE-FMT` | `docker compose run --rm --build backend-format` |
| `BE-ALL` | `docker compose --profile test run --rm --build backend-test mvn -B clean verify` |
| `BE-MOD <module>` | `docker compose --profile test run --rm --build backend-test mvn -B -pl <module> -am verify` (same `-pl … -am` form the repo already uses for the smoke test; quicker loop, `BE-ALL` still required at the end) |
| `E2E` | `docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify` |
| `FE` | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` (`package.json` scripts: `format`, `format:check`, `test` = `vitest run`, `build` = `tsc --noEmit && vite build`) |
| `PIPE` | `bash scripts/precommit.sh` |

| Task | Covers | Description | Validator | Status |
|---|---|---|---|---|
| **A. auth-service: data, switch, password rule** | | | | |
| T01 | — | `git fetch` + fast-forward local `main`; confirm `feature/public-signup` contains it (memory rule "pull main before a feature"); set the feature `IN_PROGRESS` in README, board and `SPRINT.md` after the owner's Gate 2 | `git log --oneline -1 main` | `DONE` |
| T02 | AC-02, AC-03, AC-05 | **New** `backend/services/auth-service/src/main/resources/db/migration/V4__public_signup.sql`: tables `signup_request` and `consent_record` exactly as design §4 (checks, indexes `(email_hash, created_at DESC)` and `(created_at)`, `UNIQUE (user_id, purpose, text_version)`, FK to `app_user`). **Changed** `src/test/java/com/faircourt/auth/AuthSchemaIT.java` (table list) and, if it lists tables, `DatabaseRoleIT.java` (the app role can select / insert / update / delete both tables) | `BE-MOD services/auth-service` | `DONE` |
| T03 | AC-09 | **New** `com/faircourt/auth/signup/SignupProperties.java` (`@ConfigurationProperties("faircourt.signup")`, `enabled`). **Changed** `src/main/resources/application.yaml` (`faircourt.signup.enabled: false`, `faircourt.services.player-url: "${PLAYER_URL:http://player-service:8080}"`, same form as playmatch-service) and `application-local.yaml` (`faircourt.signup.enabled: true`). `application-staging.yaml` unchanged (stays off). **New** test `SignupSwitchConfigTest` (TC-26) | `BE-MOD services/auth-service` | `DONE` |
| T16 | AC-07 | Password minimum 12 → 15 for every new password (OD-46 = b), shared with Password reset. **Changed** `passwordreset/PasswordRules.java` (`MIN_LENGTH = 15`, Javadoc), `src/test/.../PasswordRulesTest.java` (replace `aTwelveCharacterPassphraseIsAccepted` and `shorterThanTwelveCharactersIsRefused` by the 14/15 boundary of TC-33), `src/test/.../PasswordResetIT.java` (add TC-34; every password used there is checked to be ≥ 15; `NEW_PASSWORD` is already 22). Login is not touched (`AccountVerifyService` does not apply the rule; TC-36) | `BE-MOD services/auth-service` | `DONE` |
| **B. auth-service: signup** | | | | |
| T04 | AC-01, AC-04 | **New** `signup/EmailRules.java` (D-8: strip, lower case `Locale.ROOT`, 3–254 chars, exactly one `@`, non-empty parts, a dot in the domain part, no whitespace or control characters; `sha256Hex(normalized)` via JDK `MessageDigest`) + `EmailRulesTest` (TC-51). **New** `signup/SignupService.requestCode` per design §4.1: switch → normalize → always BCrypt a fresh 8-digit `SecureRandom` code → read `app_user` → `TransactionTemplate`: `pg_advisory_xact_lock(<first 8 bytes of the email hash as a long>)`, delete rows older than 24 h, count last hour / last 60 s, over a limit → return; else consume this email's open rows and insert one row (`code_hash` NULL for an existing account) → mail after commit | `BE-MOD services/auth-service` | `DONE` |
| T05 | AC-01 | Mail: **new** `signup/SignupMailSender.java` built like `passwordreset/ResetMailSender.java` (own virtual-thread executor, error type only in the log, CR/LF can never reach a header because the address comes from `EmailRules`). Texts exactly as the approved design §7 table (subjects "Your FairCourt code" and "Your FairCourt account"). Name recorded under "Deviations" if the implementer widens `ResetMailSender` instead | `BE-MOD services/auth-service` | `DONE` |
| T06 | AC-02, AC-03, AC-05, AC-07, AC-10 | `SignupService.complete` per design §4.2: check order of design §3.2 → always BCrypt the password and compare the code (real or dummy hash, outside any lock) → transaction A (row `FOR UPDATE`; expired / wrong / 5 tries / set `planned_user_id`) → `PlayerClient` → transaction B (row `FOR UPDATE`, insert `app_user` with `id = planned_user_id`, two `consent_record` rows, consume all open rows of the email hash) → unique violation on `ux_user_email_ci` or a dead row in B → 401 + one warning line `signup.orphan_profile userId=<id>`. **New** `signup/ConsentPurpose.java` (`ACCOUNT`, `PLAY`), `signup/ConsentTexts.java` (current versions `ACCOUNT-draft-2026-12-15`, `PLAY-draft-2026-12-15`) + `ConsentTextsTest` (TC-50), **new** `signup/PlayerClient.java` (`RestClient`, 2 s connect / 5 s read, as playmatch-service's client; any I/O error or 5xx → `ApiException(SERVICE_UNAVAILABLE)`; 4xx → `INTERNAL_ERROR`) | `BE-MOD services/auth-service` | `DONE` |
| T07 | AC-01…AC-07, AC-09 | **New** `signup/SignupController.java` (thin, `Cache-Control: no-store`), `signup/RequestSignupCodeRequest.java`, `signup/CompleteSignupRequest.java`, `signup/ConsentAcceptance.java` (records). **Changed** `security/SecurityConfig.java`: permit `POST /api/v1/auth/signup/code` and `POST /api/v1/auth/signup` | `BE-MOD services/auth-service` | `DONE` |
| T08 | AC-01…AC-07, AC-09, AC-10 | Tests. **New** `SignupIT` (TC-01…TC-25, TC-27, TC-28; `TestMailConfig` recording sender and `MovableClock`; player-service replaced by a JDK `HttpServer` stub started in the test, like `MemberAttendanceIT` in playmatch-service; `OutputCaptureExtension` for the log checks), **new** `SignupDisabledIT` (TC-25, property `faircourt.signup.enabled=false`). **Changed** `AuthServiceAccessIT` (TC-29) | `BE-MOD services/auth-service` | `DONE` |
| **C. playmatch-service: member join `PENDING`** | | | | |
| T10 | AC-11 | **Changed** `backend/services/playmatch-service/src/main/java/com/faircourt/playmatch/attendance/MemberAttendanceService.java`: the game row is already read `FOR SHARE`; read `host_user_id` in the same query; insert state `READY` when `userId` equals it, else `PENDING` (deviation from §11, OD-42 = b). **Changed tests**: `MemberAttendanceIT` (tests that expect `READY` for a non-host member now expect `PENDING`: `aMemberJoinsAnOpenGameAsReadyWithOneRowAndTheGivenName` renamed, `joiningAgainReturnsTheSameRow…`, `myAttendanceByUserAndByAttendanceReturnOnlyTheOwnState` if it relies on a joined `READY` row; new TC-37…TC-39), `HostAttendanceIT` (TC-40), `MatchSuggestionsIT` (TC-41), `backend/tests/e2e-smoke/src/test/java/com/faircourt/e2e/HostGuestFlowE2E.java` step 2 (`hostCreatesATwoCourtDoublesGameAndEightMembersJoinReady`: the 8 members now join `PENDING`, the host approves each through `PATCH /api/v1/host/games/{id}/attendance/{attendanceId}`, then the board shows 8 `READY`; TC-42). The seeded demo rows are written by the seeder as `READY` and do not change | `BE-MOD services/playmatch-service`, then `E2E` | `DONE` |
| **D. gateway** | | | | |
| T09 | AC-04, AC-06 | **Changed** `routing/GatewayRouteTable.java` (two PUBLIC POST routes to `authUrl`, names `signup-code` and `signup`), `ratelimit/RateLimitFilter.java` (both paths in `AUTH_WRITES`; new group `signup-code` for `POST /api/v1/auth/signup/code`, checked **in addition** to the `auth` group), `ratelimit/RateLimitProperties.java` (new `Limit signupCode`), `src/main/resources/application.yaml` (`signup-code: {limit: 10, window: 1h}`), `security/GatewaySecurityConfig.java` (both paths added to the `RequestBodyLimitFilter` list). **Changed tests** `GatewayAccessMatrixIT` (TC-30, TC-32), `RateLimitIT` (TC-31), `StubService` (answers the two auth routes) | `BE-MOD services/gateway` | `DONE` |
| **E. frontend** | | | | |
| T11 | AC-07, AC-08, AC-09 | **New** `frontend/src/api/signup.ts` (`requestSignupCode(email)`, `completeSignup({...})`), `frontend/src/features/signup/SignupPage.tsx` (`/signup`), `frontend/src/features/signup/SignupVerifyPage.tsx` (`/signup/verify`; email from router state, field shown when missing), optional `features/signup/ConsentChecks.tsx`. **Changed** `frontend/src/routes/AppRoutes.tsx` (two routes), `frontend/src/features/login/LoginPage.tsx` ("Create an account" link), `frontend/src/copy/en.ts` (approved strings of design §7; `login.title` → "Sign in"; `reset.tooShort` → "Use at least 15 characters."; consent version constants next to the texts), `frontend/src/lib/passwordRules.ts` (`MIN_PASSWORD_LENGTH = 15`). Reuse `AuthPageShell`, `TextField`, `Button`, `ErrorBanner`, `useMutation`. **New** tests `frontend/src/lib/passwordRules.test.ts` (TC-35), `frontend/src/copy/consentVersions.test.ts` (TC-50, frontend half) | `FE` | `DONE` |
| **F. checks, review, docs** | | | | |
| T12 | AC-01, AC-02, AC-05, AC-11 | Live check on the Docker stack (`docker compose up -d --build auth-service gateway playmatch-service frontend`): TC-47, TC-48 with throw-away `signup-test-<n>@faircourt.local` addresses. Removing those rows afterwards needs the owner's OK (hard rule 3) | manual script, output in "Commands executed" | `DONE` (TC-47, TC-48 live, see Acceptance evidence) |
| T13 | AC-08 | Visual check at 320 / 375 / 1280 px (TC-44…TC-46) | owner | `TODO` |
| T14 | — | `PIPE` green; fresh-session review on Opus (`privacy-reviewer`, `scope-guardian`); fixes; `review.md` | `PIPE` | `DONE` (review round 1 fixes applied 2026-12-15, see "Review fixes"; owner decisions in `review.md` still open) |
| T15 | — | Docs: `API Document/backend.md` (two new routes and their codes; member join answers `PENDING` for non-host members; the `POST /auth/password/reset` row changes "password 12–72 **bytes**" to "password 15 characters to 72 bytes"), `API Document/frontend.md` (`/signup`, `/signup/verify`, `/login` link and title, `/reset-password` message), this file's evidence, feature README, board, `SPRINT.md` | review | `DONE` (API Document and this file; feature README, board and SPRINT.md left to the main session) |

## Test cases

Approved at Gate 2 together with the tasks. Oracle = where the expected value comes from. "Row counts unchanged" means
`app_user`, `consent_record`, `signup_request` (and `failed_attempts`) and the player stub's call count are compared
before and after. Approved texts are quoted from design §7.

### auth-service — `SignupIT` (stubbed player-service, recording mail sender, movable clock)

| TC | Covers | Layer | Given | When | Then (status, body, rows, message) | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | IT `SignupIT` | switch on; no account for `new-1@faircourt.local` | `POST /api/v1/auth/signup/code {"email":"New-1@FairCourt.local "}` | `202`, body `{}` (`JsonAllowlist.assertOnlyFields(body)` with no allowed path); one `signup_request` row, `email_hash` = SHA-256 hex of `new-1@faircourt.local`, `code_hash` starts with `{bcrypt}`, `consumed_at` null, `expires_at` = clock + 10 min; one mail to `new-1@faircourt.local`, subject "Your FairCourt code", body "Your FairCourt code to create an account is {8 digits}. It is valid for 10 minutes. If you did not ask for it, ignore this mail."; `app_user` count unchanged | design §4.1, §7 |
| TC-02 | AC-01 | IT `SignupIT` | an account `member-1@faircourt.local` exists | same request for that email | `202`, body byte-identical to TC-01; one row with `code_hash` NULL; one mail, subject "Your FairCourt account", body the approved "already have one" text, no 8-digit number in it; that account's `password_hash` and `password_changed_at` unchanged | design §4.1, §7; OWASP (same answer) |
| TC-03 | AC-01 | IT `SignupIT` | as TC-01 and TC-02 | 10 requests each for new and existing emails (different addresses, no limit hit) | median response times within the bound the existing rough timing test in `PasswordResetIT` uses (copied, not invented) | design §8 "Enumeration"; F21 precedent |
| TC-04 | AC-01 | IT `SignupIT` | recording mail sender set to `failing` | code request for a new email | `202 {}`; row inserted; log line holds the error type only (no address, no code) | design §4.1 step 6; F21 TC-09 |
| TC-05 | AC-01 | IT `SignupIT` | — | email `"a@b.co\r\nBcc: x@y.z"`, `"no-at-sign"`, `"a@b"`, `"a b@c.de"`, 255 chars | each `400 VALIDATION_FAILED`; no row, no mail | design D-8 |
| TC-06 | AC-04 | IT `SignupIT` | one code sent to a new email | second request after 5 s; third after 61 s | second: `202 {}`, still 1 row, 1 mail; third: `202`, 2 rows (older one `consumed_at` set), 2 mails | design §5.1 (1 per 60 s) |
| TC-07 | AC-04 | IT `SignupIT` | new email; and separately an existing-account email | 4 requests 61 s apart within one hour; then one more after the hour | first 3: a row and a mail each; 4th: `202 {}`, no row, no mail; after the hour: allowed again. Same counts for the existing-account email (its mails are the "already have" mail) | design §5.1 (3 per hour, both kinds) |
| TC-08 | AC-04 | IT `SignupIT` | new email | 10 parallel code requests | all `202`; exactly 1 row and 1 mail | design §4.1 (advisory lock) |
| TC-09 | — | IT `SignupIT` | rows created 25 h and 23 h ago for other emails | any code request | the 25 h row is gone, the 23 h row stays | design D-2 (24 h prune) |
| TC-10 | AC-02 | IT `SignupIT` | code sent to a new email; stub answers `200 {playerId, displayName}` | `POST /api/v1/auth/signup` with the right code, password `"a brand new passphrase"`, `displayName "Lan"`, consents `ACCOUNT`/`PLAY` with the current versions | `201`, body `{}` (allowlist: none); 1 `app_user` (normalized email, `password_hash` `{bcrypt}…`, `id` = row's `planned_user_id`); 2 `consent_record` rows (purposes `ACCOUNT`, `PLAY`, versions `ACCOUNT-draft-2026-12-15`, `PLAY-draft-2026-12-15`, `accepted_at` = clock); stub got exactly one `POST /internal/v1/players/members` with `{userId = app_user.id, displayName "Lan"}`; every open row of the email consumed | design §4.2 |
| TC-11 | AC-02 | IT `SignupIT` | after TC-10 | `POST /internal/v1/auth/verify` with that email and password | `200` with `userId` = the new account id | design §1 ("signs in normally") |
| TC-12 | AC-03 | IT `SignupIT` | a code was requested for a new email | nothing else | `app_user` has no row for that email | design §8 "pre-hijacking" |
| TC-13 | AC-03 | IT `SignupIT` | codes requested as needed | finish with: a wrong code; the right code after clock + 11 min; the right code a second time after success; the older code after a newer request; a never-requested email; an existing-account email with any 8 digits | every answer `401`, identical body except `requestId` (`code` `UNAUTHENTICATED`); no `app_user` / `consent_record` change; stub not called | design §3.2 (one 401 body) |
| TC-14 | AC-03 | IT `SignupIT` | a code was requested | 5 wrong finishes, then the right code | 5 × `401`; `failed_attempts` = 5 and the row consumed; right code → `401`; no account | design §5.1 |
| TC-15 | AC-03 | IT `SignupIT` | a code was requested | 24 parallel wrong finishes | `failed_attempts` exactly 5, row consumed | design §8; F21 precedent |
| TC-16 | AC-05 | IT `SignupIT` | a code was requested | finish with: consents missing `PLAY`; empty list; unknown purpose `ADS`; `ACCOUNT` twice | each `400 VALIDATION_FAILED`; row counts unchanged (`failed_attempts` 0); stub not called; the right code still works afterwards | design §3.2, §5.5 |
| TC-17 | AC-05 | IT `SignupIT` | a code was requested | finish with `ACCOUNT-draft-2000-01-01` | `409 STATE_CONFLICT`; row counts unchanged; then the same code with current versions → `201` | design §3.2 (409 case) |
| TC-18 | AC-07 | IT `SignupIT` | a code was requested | finish with passwords of 14 characters, 73 ASCII bytes, the email itself, `"passwordpassword"` | each `400 VALIDATION_FAILED`; row counts unchanged; then a 15-character password → `201` | OD-46 = b; design §5.2 |
| TC-19 | AC-02 | IT `SignupIT` | a code was requested | `displayName` `""`, `"   "`, 81 code points, `"Lan\u0007"` | each `400`; row counts unchanged; stub not called | design §5.3 (same rule as `MemberProfileService.cleanName`) |
| TC-20 | AC-10 | IT `SignupIT` | a code was requested | two parallel finishes with the right code | one `201`, one `401`; 1 `app_user`, 2 consent rows; every stub call carried the same `userId` | design §4.2 failure table |
| TC-21 | AC-10 | IT `SignupIT` | a code was requested; stub stopped (port closed), then a second run where it answers `500` | finish | `503 SERVICE_UNAVAILABLE` both times; no `app_user`, no consent row; row still open, `planned_user_id` set; stub back to `200` → same code → `201`, `app_user.id` = that `planned_user_id` | design §4.2 step 4, AD-15, AD-16 |
| TC-22 | AC-10 | IT `SignupIT` | a code was requested; the stub's handler advances the movable clock by 11 min before answering `200` | finish | `401`; no `app_user`; exactly one log line containing `signup.orphan_profile userId=<planned_user_id>` and neither the email nor the display name | design §4.2 failure table |
| TC-23 | AC-10 | IT `SignupIT` | a code was requested; the stub's handler inserts an `app_user` with the same email before answering | finish | `401`; exactly one `app_user` for the email (the inserted one, password unchanged); one `signup.orphan_profile` line | design §4.2 step 6 |
| TC-24 | AC-06 | IT `SignupIT` | an existing account | code request and finish for its email with any code | `202` / `401`; its `password_hash`, `password_changed_at` and consent rows unchanged | design §8 "existing accounts untouched" |
| TC-25 | AC-09 | IT `SignupDisabledIT` | `faircourt.signup.enabled=false` | code request and finish for a new and an existing email | each `404 NOT_FOUND`; no `signup_request` row, no mail; stub not called | design §5.4 |
| TC-26 | AC-09 | unit `SignupSwitchConfigTest` | the YAML files on the classpath | read `application.yaml`, `application-local.yaml`, `application-staging.yaml` | `faircourt.signup.enabled` is `false`, `true`, absent (so `false`) | design §5.4 |
| TC-27 | AC-05 | IT `SignupIT` (`OutputCaptureExtension`) | the flows of TC-01, TC-02, TC-10, TC-13 | the whole captured output | contains none of: the codes, the passwords, the emails, `"Lan"`; `email_hash` ≠ the email; `code_hash` ≠ the code | design §8 "Secrets"; §7 (blueprint) |
| TC-28 | AC-02 | IT `SignupIT` | after TC-10 | read `consent_record` | exactly purpose, text version, time and user id; no IP or user-agent column exists | design §5.5 |

### Other backend tests

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-29 | AC-06 | IT `AuthServiceAccessIT` | auth-service | `POST` with an empty JSON body to both routes; `GET`/`PUT` to both | `POST` reaches the controller (`400 VALIDATION_FAILED`, not `401`); other methods answer as the existing password-reset test expects for non-opened methods | existing `passwordResetRoutesAreOpenForPostOnly…` pattern |
| TC-30 | AC-06 | IT `GatewayAccessMatrixIT` | stub auth-service | each caller kind (anonymous, guest cookie, member session, host session, other account) `POST` both paths with a CSRF token; then without a token; then `GET` | with token: forwarded, the stub's status comes back, the stub saw no `X-Internal-Identity`, no `Cookie` header; without token: `403 CSRF_TOKEN_INVALID`; `GET`: `401` for an anonymous or guest-cookie caller, `403` for a signed-in caller (account, host, other account); nothing is forwarded either way (unknown routes answer 401, owner 2026-11-17; the `403` for signed-in callers accepted by the owner 2026-12-15) | AD-14; existing password-reset rows |
| TC-31 | AC-04 | IT `RateLimitIT` | default limits | 11 code requests from one address within one hour (windows set by test config); 11 finishes within one minute | 11th code request: `429`, `Retry-After`, body code `TOO_MANY_REQUESTS`; a second address still forwarded; 11th finish: `429` (auth group) | design D-5; F27 §5.3 |
| TC-32 | AC-06 | IT `GatewayAccessMatrixIT` | — | body of 4097 bytes to both paths | `400 VALIDATION_FAILED`, not forwarded | `RequestBodyLimitFilter` (4 KB) |
| TC-33 | AC-07 | unit `PasswordRulesTest` | — | `validate` with 14 characters (`"fourteen chars"`), 15 characters (`"fifteen chars!!"`), `"a1".repeat(36)` (72 bytes), `"a".repeat(73)`, `"é".repeat(37)` | 14 → exception; 15 → ok; 72 bytes → ok; 73 bytes → exception; 74 bytes → exception | OD-46 = b |
| TC-34 | AC-07 | IT `PasswordResetIT` | a reset code was sent | reset with a 14-character password; then the same code with a 15-character one | `400`, code not used up; then `204` | OD-46 = b (applies to reset) |
| TC-36 | AC-07 | IT `AccountVerifyIT` | an account whose existing password has 12 characters (hash inserted directly) | `POST /internal/v1/auth/verify` with it | `200` | OD-46 = b ("existing passwords keep working") |
| TC-37 | AC-11 | IT `MemberAttendanceIT` | an open game hosted by account H; account M ≠ H | M joins | internal route `200 {"attendanceState":"PENDING","created":true}`; one row `PENDING` with `available_since` set | OD-42 = b |
| TC-38 | AC-11 | IT `MemberAttendanceIT` | same game | H joins | internal route `200`, state `READY`, `created:true` | OD-42 = b |
| TC-39 | AC-11 | IT `MemberAttendanceIT` | M joined (`PENDING`) | M joins again | internal route `200`, `PENDING`, `created:false` (through the gateway: `201` for the first join, `200` for a repeat, body `{"attendanceState"}` only); row count and row unchanged | My attendance design (repeat join) |
| TC-40 | AC-11 | IT `HostAttendanceIT` | M is `PENDING` (member row, not a guest) | H `PATCH … {"state":"READY"}`; for a second member H `PATCH … {"state":"LEFT"}`, then that member joins again | `200 READY`, `available_since` unchanged; `200 LEFT`; re-join → `409 STATE_CONFLICT`, row count unchanged | `AttendanceService` / `AttendanceState.hostMayMoveTo` (read 2026-12-15: no guest-only check); OD-15, My attendance D-4 |
| TC-41 | AC-11 | IT `MatchSuggestionsIT` | doubles game, 3 `READY` + 1 `PENDING` member | host asks for suggestions | `noSuggestionReason` = `WAITING_FOR_PLAYERS`; the pending member's id is in no proposal | §14 pool = `READY` only |
| TC-42 | AC-11 | E2E `HostGuestFlowE2E` | the stack | step 2: 8 members join, the host approves each | each join answers `PENDING`; after 8 approvals the board shows 8 `READY`; every later step of the §0 flow passes unchanged | OD-42 = b; §0 demo |
| TC-49 | — | IT `AuthSchemaIT`, `DatabaseRoleIT`, `SchemaBoundaryTest` | migrated schema | run | `signup_request`, `consent_record` listed; the app role can read and write them; no SQL mentions another schema | conventions (schema boundary), OD-39 |
| TC-50 | AC-05 | unit `ConsentTextsTest` + vitest `copy/consentVersions.test.ts` | — | read the version constants | backend and frontend both equal `ACCOUNT-draft-2026-12-15` and `PLAY-draft-2026-12-15` (a text change without a version change shows up in review because these tests pin the pair) | design D-7 |
| TC-51 | AC-01 | unit `EmailRulesTest` | — | valid: `a@b.co`, `Lan.Nguyen+x@mail.example.vn`; invalid: as TC-05 plus `@b.co`, `a@.co`, `a@@b.co` | valid normalize to lower case and trimmed; invalid refused; `sha256Hex` of a known input equals its known digest | design D-8 |

### Frontend

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-35 | AC-07 | vitest `lib/passwordRules.test.ts` | — | `checkNewPassword(email, …)` with 14 chars, 15 chars, 73 bytes, the email | `'tooShort'`, `null`, `'tooLong'`, `'sameAsEmail'` | OD-46 = b |
| TC-44 | AC-08, AC-09 | manual browser | stack up | `/signup`: empty submit; valid email; server switched off (`faircourt.signup.enabled=false` on a rebuilt auth-service); 11 fast requests; auth-service stopped | button disabled while saving; success shows "Check your email. If this address can be used for a new account, the mail has a code that is valid for 10 minutes." and "I have a code"; off → "Creating an account is not open yet."; 429 → "Too many requests. Wait a moment and try again."; down → error banner with Try again | design §7 copy |
| TC-45 | AC-05, AC-07, AC-08 | manual browser | a code in Mailpit | `/signup/verify`: both boxes unticked at load; submit without ticks; passwords differ; 14 characters; wrong code; outdated version (edit request in DevTools); success | "Tick both boxes to create your account."; "The two passwords are different."; "Use at least 15 characters."; "The code is wrong or has expired."; "The text you agreed to has changed. Reload the page and try again."; success "Your account is ready. Sign in with your email and password." + Sign in link; password fields empty after each error; consent labels start with "PLACEHOLDER:" | design §7 |
| TC-46 | AC-08 | visual (owner) | — | `/signup`, `/signup/verify`, `/login` (title "Sign in", "Create an account" link), `/reset-password` (15-character message) at 320 / 375 / 1280 px | no sideways scroll, ≥ 44 px targets, visible focus, checkbox labels clickable | §16, F16 check list |
| TC-47 | AC-01, AC-02, AC-05 | live (T12) | stack up, Mailpit http://localhost:9094 | sign up `signup-test-<n>@faircourt.local` through the UI; ask a code for `host@faircourt.local`; sign in with the new account; `docker compose logs auth-service gateway player-service` searched for the codes, the password and the test email | code mail for the new address, "already have an account" mail for the host; sign-in works; 0 log lines with a code, the password or the email | design §1, §8 |
| TC-48 | AC-11 | live (T12) | the new account, the demo game | join the demo game; host opens the board | My game shows "Waiting for host approval"; host board shows the member as Pending with Approve and Reject; Approve → Ready | OD-42 = b |

(TC numbers follow the design's list, extended; TC-35 and TC-36 sit in the tables where their layer is.)

### AC → TC

- AC-01: TC-01, TC-02, TC-03, TC-04, TC-05, TC-47, TC-51
- AC-02: TC-10, TC-11, TC-19, TC-28, TC-47
- AC-03: TC-12, TC-13, TC-14, TC-15
- AC-04: TC-06, TC-07, TC-08, TC-31
- AC-05: TC-16, TC-17, TC-27, TC-45, TC-47, TC-50
- AC-06: TC-24, TC-29, TC-30, TC-32
- AC-07: TC-18, TC-33, TC-34, TC-35, TC-36, TC-45
- AC-08: TC-44, TC-45, TC-46
- AC-09: TC-25, TC-26, TC-44
- AC-10: TC-20, TC-21, TC-22, TC-23
- AC-11: TC-37, TC-38, TC-39, TC-40, TC-41, TC-42, TC-48
- no AC (hygiene): TC-09, TC-49

## Facts settled by reading code (2026-12-15)

- **Approve / Reject of a pending member:** works without change. `playmatch/attendance/AttendanceService.changeState`
  locks the attendance row by `(id, game_id)` and checks only `AttendanceState.hostMayMoveTo` (`PENDING → READY | LEFT`);
  there is no guest-only check. The host board frontend (`features/host-board/AttendanceActions.tsx`) maps actions by
  state only (`PENDING`: Approve, Reject); its copy (`hostBoard.approve` "Approve", `reject` "Reject", `rejectTitle`,
  `rejectBody`) is generic. My game (`features/my-game/StateCard.tsx`) renders `PENDING` with `myGame.pendingBody`;
  `features/public-game/JoinButton.tsx` navigates to My game after any successful join. No new copy needed.
- **12-character minimum in `API Document/`:** yes, once: `API Document/backend.md`, row `POST /auth/password/reset`
  ("password 12–72 **bytes**"). `API Document/frontend.md` does not mention the number. Changed in T15.
- **Affected existing tests (read):** `PasswordRulesTest` (two 12-character cases), `MemberAttendanceIT` (non-host joins
  expect `READY`), `backend/tests/e2e-smoke/.../HostGuestFlowE2E.java` step 2 (eight members join and are expected
  `READY` at once). The §0 demo itself is unchanged: the seeder writes the 8 `READY` rows directly
  (`playmatch/seed/LocalDemoSeeder`).

## Files

Planned (from the tasks); the table is completed during the build.

| File | Added / changed | Why |
|---|---|---|
| `backend/services/auth-service/src/main/resources/db/migration/V4__public_signup.sql` | added | T02 |
| `backend/services/auth-service/src/main/java/com/faircourt/auth/signup/*` | added | T03–T07 |
| `backend/services/auth-service/src/main/java/com/faircourt/auth/passwordreset/PasswordRules.java` | changed | T16 |
| `backend/services/auth-service/src/main/java/com/faircourt/auth/security/SecurityConfig.java`, `src/main/resources/application.yaml`, `application-local.yaml` | changed | T03, T07 |
| `backend/services/auth-service/src/test/java/com/faircourt/auth/{SignupIT,SignupDisabledIT,EmailRulesTest,ConsentTextsTest,SignupSwitchConfigTest}.java` | added | T03–T08 |
| `backend/services/auth-service/src/test/java/com/faircourt/auth/{AuthSchemaIT,DatabaseRoleIT,AuthServiceAccessIT,PasswordRulesTest,PasswordResetIT,AccountVerifyIT}.java` | changed | T02, T08, T16 |
| `backend/services/playmatch-service/src/main/java/com/faircourt/playmatch/attendance/MemberAttendanceService.java` | changed | T10 |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/{MemberAttendanceIT,HostAttendanceIT,MatchSuggestionsIT}.java`, `backend/tests/e2e-smoke/src/test/java/com/faircourt/e2e/HostGuestFlowE2E.java` | changed | T10 |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/{routing/GatewayRouteTable,ratelimit/RateLimitFilter,ratelimit/RateLimitProperties,security/GatewaySecurityConfig}.java`, `src/main/resources/application.yaml` | changed | T09 |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/{GatewayAccessMatrixIT,RateLimitIT,StubService}.java` | changed | T09 |
| `frontend/src/{api/signup.ts,features/signup/*,lib/passwordRules.test.ts,copy/consentVersions.test.ts}` | added | T11 |
| `frontend/src/{routes/AppRoutes.tsx,features/login/LoginPage.tsx,copy/en.ts,lib/passwordRules.ts}` | changed | T11 |
| `API Document/backend.md`, `API Document/frontend.md` | changed | T15 |

Deleted files: none (deletions need explicit owner consent). No applied migration edited (auth V1–V3 untouched).

## Stop and ask

The build loop stops and asks the owner when:

- a change would edit an applied migration, drop or rewrite existing rows, or delete the throw-away live-check accounts
  (hard rule 3);
- a test outside the list above (other than the named `MemberAttendanceIT`, `HostAttendanceIT`, `MatchSuggestionsIT`,
  `HostGuestFlowE2E`, `PasswordRulesTest`, `PasswordResetIT` changes) starts failing because member joins are now
  `PENDING` or the minimum is 15 — that would be a behaviour change nobody approved;
- a pending member needs different handling or any new copy on the host board or My game;
- `pg_advisory_xact_lock` or the default grants of `postgres/init/02-service-roles.sh` do not behave as the design
  assumes (needs a different locking or grant approach);
- any new dependency, environment variable, route, page or copy string beyond design §3, §7 and this plan appears
  necessary;
- the rough timing test (TC-03) cannot be made stable without changing the design's equal-work approach;
- a validator cannot run (Docker down, WSL stopped) — report, do not mark tasks `DONE`.

## Commands executed

Only commands that were actually run, with their real result. Backend group (T01 to T10, T16), frontend and live check (T11, T12)
run on 2026-12-15; the review-fix round is the last section of this list. Machine for every row: Windows PC, WSL Ubuntu, Docker
Engine in WSL (not verified on macOS arm64).

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-15 | Windows PC, WSL Ubuntu | `git fetch origin` and `git merge-base --is-ancestor origin/main HEAD` (T01) | PASS (branch contains `origin/main`) |
| 2026-12-15 | Windows PC, WSL Ubuntu | `BE-MOD services/auth-service` after T02, T03, T16 (first run, before formatting) | FAIL: `spotless:check` violations in the new test code only; fixed with `BE-FMT` |
| 2026-12-15 | Windows PC, WSL Ubuntu | `BE-FMT` (`docker compose run --rm --build backend-format`), run after each group | PASS |
| 2026-12-15 | Windows PC, WSL Ubuntu | `BE-MOD services/auth-service` after T02 to T08 and T16 | PASS: 85 tests, 0 failures (`SignupIT` 26, `SignupDisabledIT` 1) |
| 2026-12-15 | Windows PC, WSL Ubuntu | `BE-MOD services/playmatch-service` after T10 | PASS: 232 tests, 0 failures |
| 2026-12-15 | Windows PC, WSL Ubuntu | `BE-MOD services/gateway` after T09 (two failed runs while writing the new matrix test: the stub also records the session-check call, and other methods answer 403 for a signed-in caller; test corrected) | PASS on the third run: 159 tests, 0 failures |
| 2026-12-15 | Windows PC, WSL Ubuntu | `BE-ALL` (`docker compose --profile test run --rm --build backend-test mvn -B clean verify`) | PASS: `BUILD SUCCESS`, all reactor modules (common-web 37 + 8, matching 20, gateway 159, auth-service 85, player-service 40, playmatch-service 232, rating-service 29; e2e-smoke skipped without its profile) |
| 2026-12-15 | Windows PC, WSL Ubuntu | `docker compose up -d --build playmatch-service` (only this service, so the E2E run sees T10) | PASS: container healthy. auth-service and gateway containers were NOT rebuilt (T12 does that) |
| 2026-12-15 | Windows PC, WSL Ubuntu | `E2E` (`docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify`) | PASS: `HostGuestFlowE2E` 12 tests, 0 failures, against the stack with the new playmatch-service |

### Frontend and live check (T11, T12), 2026-12-15, Windows PC, WSL Ubuntu

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-15 | Windows PC, WSL Ubuntu | `FE` (`docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"`) | PASS: Prettier check clean, vitest 14 files / 99 tests passed (new: `passwordRules.test.ts` 3, `consentVersions.test.ts` 2), `tsc --noEmit && vite build` built |
| 2026-12-15 | Windows PC, WSL Ubuntu | `docker compose up -d --build auth-service gateway playmatch-service frontend`, then `docker compose ps` | PASS: all services healthy; auth-service log `Migrating schema "auth" to version "4 - public signup"` |
| 2026-12-15 | Windows PC, WSL Ubuntu | live script (python3 `urllib`, through the gateway http://localhost:9090 with CSRF and cookie jar, Mailpit http://localhost:9094 API for the codes; the script was in the session scratchpad, not in the repo) | PASS for every check listed under TC-47 and TC-48 below. First run stopped at the host login with `429` (the `auth` group allows 10 per minute per address and the script had used about 8); repeated after waiting 60 s with `live2.py` / `live3.py` (same helpers) |
| 2026-12-15 | Windows PC, WSL Ubuntu | log scan: `docker compose logs --no-color auth-service gateway player-service playmatch-service` (317 lines) searched for the real code, the new email's local part, the password, the display name | PASS: 0 hits each. The only signup lines are the one-line request logs (method, path, status, ms) |

## Acceptance evidence

One truth per AC. A row says "backend" when only the IT layer was checked; the live and frontend rows are listed under the same AC at the end of the table. Visual rows (T13) are the owner's.

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01, TC-02, TC-03, TC-04, TC-05, TC-51 | PASS (backend) | `SignupIT`, `EmailRulesTest`, `BE-MOD services/auth-service` 2026-12-15. TC-47 (live): see the live row below |
| AC-02 | TC-10, TC-11, TC-19, TC-28 | PASS (backend) | `SignupIT` (account, two consent rows, profile call, sign-in through the internal verify route, name rules, consent columns). TC-47 (live): see the live row below |
| AC-03 | TC-12, TC-13, TC-14, TC-15 | PASS | `SignupIT` (no account before the finish, one 401 body for every bad code, 5 tries, 24 parallel guesses give exactly 5) |
| AC-04 | TC-06, TC-07, TC-08, TC-31 | PASS | `SignupIT` (60 s and 3 per hour for new and existing emails, 10 parallel requests give 1 row and 1 mail), gateway `RateLimitIT` (test-scale limits, see Deviations) |
| AC-05 | TC-16, TC-17, TC-27, TC-50 | PASS (backend) | `SignupIT` (400 and 409 with unchanged counts, log scan), `ConsentTextsTest`. TC-50 frontend half: see the row below; TC-45 (browser) NOT VERIFIED (owner, T13) |
| AC-06 | TC-24, TC-29, TC-30, TC-32 | PASS | `SignupIT`, `AuthServiceAccessIT`, gateway `GatewayAccessMatrixIT` (four caller kinds, no identity header, no cookie, 4 KB cap) |
| AC-07 | TC-18, TC-33, TC-34, TC-36 | PASS (backend) | `SignupIT`, `PasswordRulesTest`, `PasswordResetIT`, `AccountVerifyIT`. TC-35: see the row below; TC-45 (browser) NOT VERIFIED (owner, T13) |
| AC-08 | TC-44, TC-45, TC-46 | NOT VERIFIED | built in T11; browser and visual checks are the owner's (T13) and were not run: NOT VERIFIED |
| AC-09 | TC-25, TC-26 | PASS (backend) | `SignupDisabledIT`, `SignupSwitchConfigTest`. TC-44 (browser) NOT VERIFIED (owner, T13) |
| AC-10 | TC-20, TC-21, TC-22, TC-23 | PASS | `SignupIT` (parallel finish, player-service down and 500, code expiring during the call, email taken during the call, one `signup.orphan_profile` line where expected) |
| AC-11 | TC-37, TC-38, TC-39, TC-40, TC-41, TC-42 | PASS (backend, E2E) | `MemberAttendanceIT`, `HostAttendanceIT`, `MatchSuggestionsIT`, `HostGuestFlowE2E` 2026-12-15. TC-48 (live): see the live row below |
| none | TC-09, TC-49 | PASS | `SignupIT` (24 h prune), `AuthSchemaIT`, `DatabaseRoleIT`, `SchemaBoundaryTest` |
| AC-07 | TC-35 | PASS | vitest `passwordRules.test.ts` 2026-12-15 (14 refused, 15 accepted, 72 / 73 bytes, same as email) |
| AC-05 | TC-50 (frontend half) | PASS | vitest `consentVersions.test.ts` 2026-12-15 (both versions pinned, `PLACEHOLDER:` prefix kept) |
| AC-01 | TC-47 (live) | PASS | `POST /auth/signup/code` for `signup-test-1797308292@faircourt.local` and for the host account: both `202 {}`, bodies identical. Mailpit: new address got "Your FairCourt code" with an 8-digit code; the host address got "Your FairCourt account" with no 8-digit number. A wrong code and the existing-account email finished with `401`, bodies identical except `requestId` (`UNAUTHENTICATED`, "Sign in or check in to continue.") |
| AC-02 | TC-47 (live) | PASS | `POST /auth/login` with the new email before the finish: `401`; finish with outdated consent version `409 STATE_CONFLICT`, with a 14-character password `400 VALIDATION_FAILED`; finish with the right code `201 {}`; same code again `401`; `POST /auth/login` `200`, `GET /me` `200` with the new `userId` and email |
| AC-05 | TC-47 (live) | PASS | log scan: the real code, the email's local part, the password and the display name appear in 0 of 317 log lines of auth, gateway, player and playmatch services |
| AC-11 | TC-48 (live) | PASS | the new account joined the seeded game "FairCourt demo session": `POST /games/{id}/join` `201 {"attendanceState":"PENDING"}`; `GET /games/{id}/me` `200 PENDING`; host board lists the member as `PENDING` (kind `MEMBER`); host `PATCH … {"state":"READY"}` `200`; member `GET /games/{id}/me` `READY`. The My game "Waiting for host approval" screen and the board's Approve / Reject buttons were not looked at in a browser (API only): NOT VERIFIED visually |
| AC-08, AC-09 | TC-44, TC-45, TC-46 | NOT VERIFIED | browser checks not run by this agent (no browser step; T13 is the owner's). The pages build and the form logic follows design §7, but the "switch off" and "11 fast requests" screens were not exercised |

## Deviations from the design

Pure internal naming and structure choices, and small departures found while building. None changes a route, a status
code, a text or a setting beyond design sections 3 and 7.

- `signup/SignupMailSender` is a new class (not `ResetMailSender` widened); same shape. `TestMailConfig` gets a
  `@Primary` `SignupMailSender` bean next to the reset one.
- `faircourt.services.player-url` is added to auth-service `application.yaml`; the 2 s connect and 5 s read timeouts are
  constants in `signup/PlayerClient` (no extra setting; the design asked for the one setting only).
- Check order (FIXED in review round 1, 2026-12-15): first built so that Bean Validation answered 400 before the switch check; now `SignupSwitchFilter` answers 404 for both routes before the body is read, validated or its content type checked, so a malformed or wrong-type body is 404 while the switch is off (`SignupDisabledIT`, new case). The service-level `requireOpen()` stays as a second gate.
- `complete` also checks, inside transaction A, that no `app_user` exists for the email (cheap guard, one 401 as for every
  bad finish), so no profile call starts for an email that already has an account. Transaction B and
  `ux_user_email_ci` stay the backstop (TC-23).
- `signup.orphan_profile` is not logged when transaction B was refused only because a parallel finish with the same code
  already created that very account (the `userId` exists in `app_user`): that profile is not an orphan, and TC-20 would
  otherwise log a false warning.
- `MemberAttendanceIT` (TC-37, TC-38): the internal member-join route answers `200 {"attendanceState","created"}` for a first and a repeat join (`created` true then false); the plan text said `201`. The gateway turns this into `201 {"attendanceState"}` for a first join and `200 {"attendanceState"}` for a repeat. The tests assert the internal `200` and the `created` flag.
- `RateLimitIT` (TC-31) runs with the test-scale limits of that class (`auth` 3 per minute, `signup-code` set to 2 per
  hour there) instead of 11 requests against the default values; the default `signup-code: 10 per 1h` is in
  `application.yaml`, and `GatewayTestBase` sets it to 100000 like the other groups so other tests are not limited.
- `GatewayAccessMatrixIT` (TC-30): for a signed-in caller (member, host, other account) a `GET` on the two paths answers
  `403`, for an anonymous or guest-cookie caller `401` (the same split the create-game row has; accepted by the owner 2026-12-15); in both cases nothing
  is forwarded. The plan said `401` for all.
- `StubService` needed no change: it already answers every unlisted path with `200 {"ok":true}` (as for the two
  password-reset routes).
- `AuthServiceAccessIT` (TC-29): an empty JSON object `{}` is sent to reach the controller and gets `400
  VALIDATION_FAILED`; a POST with no body and no content type is only asserted `!= 401` (as the password-reset row does).
- New tests beyond the plan's file list: `SignupPlayerStub` (shared JDK-HttpServer stand-in for player-service in the two
  signup ITs) and one `DatabaseRoleIT` case for the two new tables.
- `PasswordRulesTest` / `PasswordResetIT`: the case that used the 12-character common password `Password1234` now uses
  the 16-character `PasswordPassword`, so the common-list rule is still tested after the length rule moved to 15.

## Deviations found in the frontend and live check (2026-12-15)

- Join answer: through the gateway, `POST /api/v1/games/{id}/join` answers `201 {"attendanceState":"PENDING"}` for a first join and `200` for a repeat (the gateway body has no `created` field; the internal route's `200 {"attendanceState","created"}` is what the backend ITs assert).
- `SignupPage` also shows "I have a code" as a link under the form (like the reset page) so a person who left the page can
  go to `/signup/verify`; no new string (same text as `signup.haveCode`).
- Frontend mapping of the 400 answer from `POST /auth/signup` was "Choose a less common password." for every 400. This was wrong: the first version did not check the email rule or control characters in the name before sending, so those 400s showed the password text (review round 1, F1; FIXED, see "Review fixes").
- The verify page always shows the email field (prefilled from router state), as the reset page does.
- Frontend 404 on the verify page shows `signup.closed`; 409 shows `signupVerify.consentChanged` (design §7).
- `copy/en.ts` gains the key group `consentVersions` (the two version ids, design D-7), not a user-facing string.
- No backend defect was found in the first live check (2026-12-15, before review); the review round then changed backend code (see "Review fixes").

## Throw-away live-check data (for the owner to decide; nothing was deleted)

- Account `signup-test-1797308292@faircourt.local` (password a 22-character test passphrase, display name "Lan Test"): rows
  in `auth.app_user`, two rows in `auth.consent_record`, rows in `auth.signup_request` (pruned automatically after 24 h),
  one `MEMBER` profile in `player.player_profile`, one attendance row (now `READY`) in the seeded game "FairCourt demo
  session" (`db8e1f53-2930-3def-902c-04e9a57758c1`), attendance id `206ea015-9833-44c4-a80a-4d59aa9250f5`.
- Mailpit holds the mails of this run (code mail to the test address, "already have an account" mail to the host address).
- Unintended change to existing data: my first approve call took the first `PENDING` row of the board, which was an old
  guest row "LiveCheck Lan" (attendance `d269e809-4593-4d9f-b011-c01c2c8d4d81`, kind `GUEST`, seeded earlier by a previous
  live check) and moved it `PENDING` → `READY` through the host `PATCH` route. The route does not allow `READY` → `PENDING`,
  so it was not undone. The owner decides whether to leave it. The test member's own row was then approved correctly.
- The dev stack also still holds the E2E games created by earlier runs (not touched).

## Files changed by the backend group

Added: `backend/services/auth-service/src/main/resources/db/migration/V4__public_signup.sql`; the package
`backend/services/auth-service/src/main/java/com/faircourt/auth/signup/` (`SignupProperties`, `EmailRules`,
`ConsentPurpose`, `ConsentTexts`, `ConsentAcceptance`, `RequestSignupCodeRequest`, `CompleteSignupRequest`,
`SignupMailSender`, `PlayerClient`, `SignupService`, `SignupController`); auth-service tests `SignupIT`,
`SignupDisabledIT`, `SignupPlayerStub`, `SignupSwitchConfigTest`, `EmailRulesTest`, `ConsentTextsTest`.

Changed: auth-service `PasswordRules`, `SecurityConfig`, `application.yaml`, `application-local.yaml`, tests
`AuthSchemaIT`, `DatabaseRoleIT`, `AuthServiceAccessIT`, `PasswordRulesTest`, `PasswordResetIT`, `AccountVerifyIT`,
`TestMailConfig`; playmatch-service `MemberAttendanceService` and tests `MemberAttendanceIT`, `HostAttendanceIT`,
`MatchSuggestionsIT`; e2e `HostGuestFlowE2E`; gateway `GatewayRouteTable`, `RateLimitFilter`, `RateLimitProperties`,
`GatewaySecurityConfig`, `application.yaml`, tests `GatewayAccessMatrixIT`, `GatewayTestBase`, `RateLimitIT`,
`GlobalLoginBudgetTest` (constructor argument for the new limit).

Deleted: none. No applied migration edited.

## Not verified

- Superseded: the first backend-group note said the running auth-service and gateway containers had the old code and no V4. That was true only before T12; V4 was applied and the containers were rebuilt in T12 (see "Frontend and live check") and again in the review-fix round.
- macOS arm64.
- The rough timing checks (TC-03) are not a proof, as in Password reset.

## Review fixes (round 1, 2026-12-15)

Source: `scope-guardian` S1 to S9 and `privacy-reviewer` P1 to P10, listed in [review.md](review.md). No new copy, no new
dependency, no new route or setting. Applied after the build, not part of the Gate 2 task list (T14).

| Fix | Findings | Outcome |
|---|---|---|
| F1 | P1 | FIXED (round 1 showed the generic banner for the email and name checks; round 2 replaced it with the owner-approved strings, T17). New pure helper `frontend/src/lib/signupInput.ts` (`isAcceptableEmail` = server `EmailRules`, `hasControlCharacters` = server `cleanName` control-character rule) with `signupInput.test.ts`. `SignupVerifyPage` and `SignupPage` run it before sending. No approved string says "invalid email" or "name has a control character" (`login.invalid` means "Email or password is incorrect"), so no text was invented: the form shows the existing generic error (`ErrorBanner`, "Something went wrong." + "Try again") and sends nothing. The server's 400 body is the same for every rule (`VALIDATION_FAILED`, "The request is invalid."; checked live), so the 400 mapping stays "Choose a less common password." but is now true by construction: after the form checks (email, name incl. control characters and 80 code points, password length in code points and 72 bytes, same-as-email, repeat, consents) the only 400 rule the form cannot know is the server's common-password list (and the one-repeated-character rule, which also reads as "too common"). Question for the owner in `review.md` (proposed strings). The false sentence in "Deviations found in the frontend" is corrected |
| F2 | P2 | FIXED. `SignupService.complete`: a row with `code_hash` NULL no longer answers 401 before transaction A. `matches` is false for it (compared with the dummy hash, forced false) and it goes through the same lock, the same `failed_attempts` update and the same 401 as a wrong code. New IT `SignupIT.aRowWithoutAHashCountsATryLikeAWrongCode` (the NULL-hash row and a wrong-code row both end with `failed_attempts = 1`, same body). Remaining: with no open row at all (never requested) the answer is still immediate; there is no row to lock |
| F3 | P3 (tests part) | FIXED (tests only). `copy/consentVersions.test.ts` pins the exact words of `signupVerify.consentAccount` / `consentPlay` next to their version ids. `ConsentTextsTest` already pinned both version constants (unchanged). The UPDATE / DELETE grant on `consent_record` is not touched: question for the owner |
| F4 | P7 | FIXED. Server `PasswordRules.isAcceptable` uses `codePointCount`; `lib/passwordRules.ts` uses `[...password].length`. Tests: `PasswordRulesTest.lengthIsCountedInCodePointsSoAnEmojiIsOneCharacter`, vitest `counts characters as code points`. The 72-byte cap is unchanged |
| F5 | S4, P8 | FIXED. New `signup/SignupSwitchFilter` (a servlet filter, no new setting): while `faircourt.signup.enabled` is false both signup paths answer `404 NOT_FOUND` with the standard body before body parsing, validation and content-type matching. `SignupDisabledIT` has a new case (malformed JSON, `{}`, a bad email, `text/plain` body, both routes: 404, no player-service call). `AuthServiceAccessIT` now runs with the switch on (it asserts the security rule and the 400 from validation). The "Check order" deviation is marked fixed |
| F6 | S2, S6, S8, P9 | FIXED. Comments in player-service `SecurityConfig`, `MemberProfileController`, `MemberProfileRequest` name auth-service as a second caller of `POST /internal/v1/players/members`. TC-37 to TC-39, the backend deviation about the join answer, the "Commands executed" intro, "Acceptance evidence" (one truth per AC), "Deviations found in the frontend", "Not verified" and the feature README Docs line are corrected. The README "Waiting for" row was not touched |
| F7 | S9 | FIXED. Comments in `RateLimitFilter`, `GatewayRouteTable`, `GatewayAccessMatrixIT` rewritten to survive Palantir; `MemberAttendanceService` Javadoc rewrapped to at most 120 characters |
| F8 | S7 | FIXED. Table names `password_reset`, `signup_request`, `consent_record` added to the auth-service row of the table in `.claude/rules/conventions.md` and of the services table in `planning/architecture/system-design.md` (nothing else changed) |

Findings that are not code fixes (owner decisions or notes) are in `review.md`: S1, S3, S5, P3 (grants), P4, P5, P10; P6 is
a verification result.

### Commands executed (review-fix round), 2026-12-15, Windows PC, WSL Ubuntu

| Command | Result |
|---|---|
| `docker compose run --rm --build backend-format` (run several times) | PASS |
| `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` | PASS: Prettier clean, vitest 15 files / 107 tests passed, `tsc --noEmit && vite build` built |
| `docker compose --profile test run --rm --build backend-test mvn -B -pl services/auth-service -am verify` | first run FAIL (`AuthServiceAccessIT.signupRoutesAreOpenForPostOnly`: switch off now answers 404, F5; the test now runs with the switch on); second run PASS: 87 tests, 0 failures (`SignupIT` 27, `SignupDisabledIT` 2) |
| `bash scripts/precommit.sh` (dev stack up) | PASS: printed `PIPELINE OK` |
| `docker compose up -d --build auth-service frontend`, `docker compose ps` | PASS: auth-service, frontend healthy |
| live check through http://localhost:9090 with `bash .live_check.sh` (curl; CSRF token and cookie jar; code read from Mailpit http://localhost:9094) for the new throw-away address `signup-test-1797309631@faircourt.local` | code request `202`; finish with email `no-at-sign` `400 VALIDATION_FAILED` (same body a weak password gets: the server cannot tell the rules apart, the form now stops these before sending); finish for `host@faircourt.local` with a made-up code `401 UNAUTHENTICATED`. Nothing was finished, so no account was created |
| `docker compose logs --no-color postgres` searched for `ux_user_email_ci` (P6) | FOUND: see `review.md` P6 |

Not verified in this round: switch off on the live stack (only the IT; no rebuild with the switch off); the new frontend
error paths in a browser (vitest tests the helper, not the page); macOS arm64.

Added files: `backend/services/auth-service/src/main/java/com/faircourt/auth/signup/SignupSwitchFilter.java`,
`frontend/src/lib/signupInput.ts`, `frontend/src/lib/signupInput.test.ts`,
`planning/sprint09-accounts/public-signup/review.md`, and the scratch script `.live_check.sh` in the repo root (untracked,
not part of the feature; delete only with the owner's OK). Deleted: none.

## Round 2: owner decisions on review round 1 (2026-12-15)

Owner answered the open review items in the conversation on 2026-12-15. New tasks (added after Gate 2, owner-approved
scope):

| Task | Decision | Description | Status |
|---|---|---|---|
| T17 | D1 | Copy `signup.invalidEmail` ("Enter a valid email address.", both forms) and `signupVerify.nameInvalid` ("Use letters, numbers and spaces in your name.", verify page) in `copy/en.ts`, shown by `SignupPage` / `SignupVerifyPage` instead of the generic banner for the client-side email and name checks; design copy table updated; vitest `copy/signupCopy.test.ts` (wording) next to `lib/signupInput.test.ts` (rules). No component-test setup exists, so the page wiring is NOT VERIFIED in a browser | `DONE` |
| T18 | D2 | Live-check data deleted (statements and counts below) | `DONE` |
| T19 | D3 | `V5__consent_record_append_only.sql`, same revoke in `postgres/init/02-service-roles.sh`, `DatabaseRoleIT` | `DONE` |
| T20 | D4 | `SignupRequestCleanup` hourly cleanup + test with the movable clock | `DONE` |
| T21 | D5 | TC-30 text and deviation say `403` for a signed-in caller on `GET`, accepted by the owner | `DONE` |
| T22 | D6 | Backlog L-41 to L-44 in `planning/ROADMAP.md` section 6, referenced from L-36 | `DONE` |

### D3 facts (read before writing)

- `postgres/init/02-service-roles.sh` (run by `scripts/db-roles.sh`) re-runs `GRANT SELECT, INSERT, UPDATE, DELETE ON ALL
  TABLES IN SCHEMA auth TO fc_auth_app` every time, which would undo the revoke. A conditional, idempotent
  `REVOKE UPDATE, DELETE ON auth.consent_record FROM fc_auth_app` (only if the table exists) now follows the grant for
  the auth service. The script runs against both `faircourt` and `faircourt_test`, so the test mirror gets the same
  effect. `bash -n` on the script: syntax OK. The script itself was not re-run on the dev database (NOT VERIFIED; V5
  alone made the revoke effective there).
- Flyway runs as `fc_auth_migrate`, the owner of the auth tables (the script moves ownership to it), so it may revoke.
  V5 checks that role `fc_auth_app` exists before revoking.
- Dev database after rebuild: auth-service log `Migrating schema "auth" to version "5 - consent record append only"` and
  `Successfully applied 1 migration to schema "auth", now at version v5`. `has_table_privilege('fc_auth_app',
  'auth.consent_record', …)`: UPDATE `f`, DELETE `f`, INSERT `t`, SELECT `t`.
- `DatabaseRoleIT.theApplicationRoleReadsAndWritesTheSignupTables` no longer updates or deletes `consent_record`; new
  `consentRecordsAreAppendOnlyForTheApplicationRole` (INSERT and SELECT work, UPDATE and DELETE fail with "permission
  denied", the row is unchanged). Test cleanup is Flyway clean as the migrate role.

### D4 facts

- Scheduling was not enabled in auth-service. `@EnableScheduling` (Spring built-in, no new dependency) sits on
  `signup/SignupRequestCleanup`. `@Scheduled(fixedDelay = EVERY_HOURS (1), initialDelay = 1, timeUnit = HOURS)`: no run at
  startup, so tests and local starts are not touched. Deletes `signup_request` rows with `created_at` older than
  `SignupService.KEEP_ROWS` (24 h) using the injected `Clock`; logs `signup.cleanup deleted=<count>` only. The prune at
  each code request is unchanged. Test: `SignupIT.theHourlyCleanupDeletesRowsOlderThan24HoursUsingTheClock` (25 h row deleted,
  23 h row kept; after the clock moves 2 h the second is deleted). The real schedule (one run an hour later) was not
  waited for: NOT VERIFIED beyond the unit of work.
- Design wording updated in sections 1, 4 and D-2 ("deleted by an hourly cleanup once older than 24 h").

### D2: live-check data deleted (psql in the `postgres` container as the DB owner user, one transaction each)

SELECT results before deleting (2026-12-15):

| Table | Rows found |
|---|---|
| `auth.app_user` | `fdf3c883-74e0-4092-8ac3-891f73f7ac7b` (`signup-test-1797308292@faircourt.local`) |
| `auth.consent_record` | `d463b4ab-5a35-4d3b-8c33-301731aac831` (ACCOUNT), `1943b805-e00f-4a51-83bf-db5639818c27` (PLAY) |
| `auth.signup_request` | `17b1fedc-524e-4717-89b0-73015a50066e` (hash of the 1797308292 address, planned user above), `5a6ade24-e45c-4059-8a02-c94efa10122f` (hash of the 1797309631 address, no account); a third row `432cf328-f0d2-4890-9d86-d5bd3896b16f` is the hash of `host@faircourt.local` (not a `signup-test` address): left in place, the cleanup removes it after 24 h |
| `player.player_profile` | `30521cef-b8e2-4369-bcb4-f2987b657ec3` ("Lan Test", user `fdf3c883-…`) |
| `playmatch.attendance` | `206ea015-9833-44c4-a80a-4d59aa9250f5` ("Lan Test", `READY`, player `30521cef-…`); guest `d269e809-4593-4d9f-b011-c01c2c8d4d81` ("LiveCheck Lan", `READY`, not a signup-test row) |
| `playmatch.match_player` for both attendances | 0 rows |
| `rating.match_feedback` for both | 0; `player.skill_assessment` of the profile: 0; `auth.guest_access` of the attendance: 0 |

Statements (each `WITH d AS (DELETE … RETURNING 1) SELECT count(*) FROM d`, inside `BEGIN … COMMIT`) and row counts:
`DELETE FROM playmatch.attendance WHERE id = '206ea015-…' AND player_id = '30521cef-…'` → 1;
`UPDATE playmatch.attendance SET state = 'PENDING' WHERE id = 'd269e809-…' AND state = 'READY' AND display_name = 'LiveCheck Lan'` → 1;
`DELETE FROM player.player_profile WHERE id = '30521cef-…' AND user_id = 'fdf3c883-…'` → 1;
`DELETE FROM auth.consent_record WHERE user_id = 'fdf3c883-…'` → 2;
`DELETE FROM auth.signup_request WHERE id IN ('17b1fedc-…', '5a6ade24-…')` → 2;
`DELETE FROM auth.app_user WHERE id = 'fdf3c883-…' AND email = 'signup-test-1797308292@faircourt.local'` → 1.
After: 0 `signup-test-%` accounts, the guest attendance is `PENDING`, 1 `signup_request` row left (the host-address row). The
scratch file `.live_check.sh` in the repo root was deleted (owner approved). Mailpit still holds the mails of the live
checks (not asked to delete).

### Round 2 live check (new throw-away address, then deleted the same way)

`signup-test-1797317147@faircourt.local` through http://localhost:9090 (auth-service rebuilt with V5): code request `202`;
finish `201 {}`; login `200`. Rows before deletion: `auth.app_user` `e2e01b47-f758-4133-a21c-9c415678d6c2`,
`auth.consent_record` `52ac1028-9603-44f2-a1a2-f7f3eb6128ce` and `e5431cad-576b-420c-ae36-21a7c5a16934`,
`player.player_profile` `16acc66e-4cf6-4eb8-af23-39a9619ef10b`, `auth.signup_request`
`19be817b-d50e-4b0d-b4c1-6eda2c8d88cf`, 0 attendance rows. Deleted in one transaction: profile 1, consent records 2,
signup_request 1, app_user 1. 0 `signup-test-%` accounts remain.

### Commands executed (round 2), 2026-12-15, Windows PC, WSL Ubuntu

| Command | Result |
|---|---|
| `docker compose run --rm --build backend-format` | PASS |
| frontend `npm run format && npm run format:check && npm test && npm run build` | PASS: 16 files / 108 tests |
| `bash scripts/precommit.sh` (dev stack up) | PASS: `PIPELINE OK`; auth-service 89 tests, 0 failures (new: cleanup test, `consentRecordsAreAppendOnlyForTheApplicationRole`), every other module 0 failures (playmatch 232) |
| `docker compose up -d --build auth-service frontend`, `docker compose ps` | PASS: both healthy; Flyway applied V5 |
| psql SELECTs and the two delete transactions (above) | PASS, counts as listed |
| live check (curl, throw-away address) | PASS: 202 / 201 / 200 |

Not verified in round 2: the new copy shown in a browser (no component tests; vitest covers the rules and the wording);
`scripts/db-roles.sh` re-run against the dev database; the real hourly schedule firing; macOS arm64.
