# F27 implementation — Security baseline

Design: [design.md](design.md) — `APPROVED` 2026-12-10 (Gate 1, owner approved every recommendation and D-1…D-7).

Status of this document: **Gate 2 approved by the owner on 2026-12-10** ("duyệt gate 2, bắt đầu implement"); the build
loop is running on branch `feature/security-baseline`.

Branch: `feature/security-baseline`. Model for the build loop: Sonnet 5.5 (implementation and tests), review on Opus.

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

Order rule: backend first, then its frontend; each group ends with its own tests green before the next group starts.
Groups A–C change only the gateway, D the services, E the frontend, F the database, G the build and CI, H the wrap-up.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | — | Branch `feature/security-baseline` from an up-to-date `main`; set the feature to `IN_PROGRESS` in README, board and SPRINT.md | `DONE` |
| **A. Response headers** | | | |
| T02 | AC-01 | `SecurityHeadersProperties` (`faircourt.security.hsts`, `faircourt.security.trusted-proxies`) + header configuration in `GatewaySecurityConfig` (§5.1); `application.yaml` defaults (`hsts: false`, empty proxy list) | `DONE` |
| T03 | AC-01 | `Cache-Control: no-store` on every `/api/**` answer, without breaking the login answer that already sets it | `DONE` |
| T04 | AC-01 | `SecurityHeadersIT`: TC-01, TC-02, TC-03 (success answer, HSTS on/off, error answers 401/404/429) | `DONE` |
| **B. Rate limiting** | | | |
| T05 | AC-05 | `ClientAddress` helper with the trusted-proxy rule (§5.4) + `ClientAddressTest` (TC-10, TC-11) | `DONE` |
| T06 | AC-03 | `RateLimiter` (fixed window, bounded LRU map, injected `Clock`) + `RateLimiterTest` (TC-07, window reset, eviction, per-key isolation) | `DONE` |
| T07 | AC-03 | `RateLimitProperties` with the five groups of §5.3 and their approved numbers; values in `application.yaml` | `DONE` |
| T08 | AC-03 | `RateLimitFilter`: group by path, `429` + `Retry-After` + `TOO_MANY_REQUESTS` body, one log line with group, key kind and truncated address; registered after `RequestIdFilter`, before authentication | `DONE` |
| T09 | AC-03 | `RateLimitIT`: TC-05, TC-06 (limited address, second address unaffected, body and header shape) | `DONE` |
| T10 | AC-04 | Global failed-login budget (D-2: addresses with a successful login in the last 24 h are spared); counted in `AccountController` after a failed verification; `LoginThrottle` untouched | `DONE` |
| T11 | AC-04 | `GlobalLoginBudgetIT`: TC-08, TC-09 | `DONE` |
| **C. Password-check cap (L-26 second half)** | | | |
| T12 | AC-04 | auth-service: cap of 8 concurrent password verifications (configurable), short wait then give up; existing verify route behaviour otherwise unchanged | `DONE` |
| T13 | AC-04 | Unit test: the cap is respected and a waiting caller is released when a slot frees; an overloaded verify answers so the gateway maps it to `503` | `DONE` |
| **D. Audit log** | | | |
| T14 | AC-06 | `AuditLog` in `common-web` (logger `audit`, fields of §5.5) + unit test that the line holds ids only | `DONE` |
| T15 | AC-06 | Call sites in playmatch-service: create game, change listing, approve / reject / mark-left attendance, confirm / start / finish / cancel match — including `outcome=DENIED` when `AccessPolicy.requireHost` refuses | `DONE` |
| T16 | AC-06 | Call site in player-service: host skill assessment (plus `DENIED`) | `DONE` |
| T17 | AC-06 | `AuditLogIT` in playmatch-service and player-service: TC-12, TC-13, TC-14 | `DONE` |
| **E. Frontend** | | | |
| T18 | AC-02 | `frontend/vite.config.ts`: `Content-Security-Policy-Report-Only` with the approved policy; try without `style-src 'unsafe-inline'` first and record the result | `DONE` |
| T19 | AC-03 | `src/api/errors.ts`: own error kind for `TOO_MANY_REQUESTS`; new copy key `errors.tooManyRequests` (approved text); used by `useAsync` / `useMutation` consumers | `DONE` |
| T20 | AC-03 | Vitest for the error mapping; browser check of one `429` on a non-login screen | `DONE` |
| **F. Database roles (OD-39)** | | | |
| T21 | AC-09 | `postgres/init/02-service-roles.sh` (fresh volume) and idempotent `scripts/db-roles.sh` (existing volume): `fc_<svc>_app` + `fc_<svc>_migrate` per service, grants and `REVOKE … FROM PUBLIC` per §4; same roles created in `faircourt_test` (D-6) | `DONE` |
| T22 | AC-09 | `.env.example` keys for the eight passwords (development-only values, warning kept) and `compose.yaml` wiring (`SPRING_DATASOURCE_USERNAME`, `SPRING_FLYWAY_USER` and the passwords per service) | `DONE` |
| T23 | AC-09 | Per-service `application.yaml`: Flyway user separate from the datasource user; test configuration uses the service's own role | `DONE` |
| T24 | AC-09 | `DatabaseRoleIT` per service: TC-18, TC-19 | `DONE` |
| T25 | AC-10 | `spring.config.import: "optional:configtree:/run/secrets/"` in every service + `SecretFileIT` (TC-20) | `DONE` |
| **G. Build and CI** | | | |
| T26 | AC-08 | Pin `postgres`, `mailpit`, `node` and the `eclipse-temurin` runtime base images by multi-arch index digest; record the `docker buildx imagetools inspect` output here | `DONE` |
| T27 | AC-07 | `.github/dependabot.yml` (maven, npm, docker, github-actions; weekly; grouped) | `DONE` |
| T28 | AC-07 | CI job "dependency scan" with OSV-Scanner, pinned by commit SHA (version and SHA looked up now and recorded here); pull requests + weekly schedule | `DONE` |
| T29 | AC-07 | `guards` job step: fail when a `uses:` line is not pinned to a 40-character commit SHA; TC-15 run once on the branch and reverted | `DONE` |
| **H. Wrap-up** | | | |
| T30 | AC-01…AC-10 | Update AD-12's row in `planning/architecture/decisions.md` to the approved wording; note the one-off `scripts/db-roles.sql` run in the feature docs | `DONE` |
| T31 | all | Full local run: stack up with digest-pinned images, browser check (home, public game, host board, map, one `429`), `scripts/precommit.sh`, end-to-end smoke test; fill "Commands executed" and "Acceptance evidence" | `DONE` |

## Test cases

Approved at Gate 2 together with the tasks. Oracle = where the expected value comes from.

| TC | Covers | Layer | Given | When | Then (status, body, rows, message) | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | IT | the gateway with default settings | `GET /api/v1/public/games/{code}` answers 200 | the answer carries `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Cross-Origin-Opener-Policy: same-origin`, `Cross-Origin-Resource-Policy: same-origin`, the approved `Permissions-Policy`, the API CSP and `Cache-Control: no-store` | design §5.1 |
| TC-02 | AC-01 | IT | `faircourt.security.hsts=false`, then `true` | any route answers | no `Strict-Transport-Security` header in the first case; `max-age=31536000; includeSubDomains` in the second | design §5.1 |
| TC-03 | AC-01 | IT | an unauthenticated call to a host route, an unknown path, and a rate-limited call | 401, 404 and 429 are written | each error answer carries the same header set and `Cache-Control: no-store`, and the body keeps `{"code","message","requestId"}` | design §5.1, blueprint §13 |
| TC-04 | AC-02 | browser | the local stack with the report-only policy | home, public game, host board and the map are opened | no CSP violation that breaks a page; every violation seen is written down with the decision taken | design §5.2 |
| TC-05 | AC-03 | IT | the authentication group limit of 10 per minute | 11 `POST /api/v1/auth/login` from one address inside one window | the 11th is `429` with `Retry-After` in seconds and body code `TOO_MANY_REQUESTS`; no login attempt is counted in `LoginThrottle` for it | design §5.3 |
| TC-06 | AC-03 | IT | one address is already limited | another address calls the same route | 200/401 as normal, never 429 | design §5.3 |
| TC-07 | AC-03 | unit | `RateLimiter` with a test `Clock`, limit 3 per minute | 3 calls, then one over the limit, then the clock moves past the window and one more call | the fourth is refused with the remaining seconds; after the window the next call is allowed; an evicted key starts fresh | design §5.3 |
| TC-08 | AC-04 | IT | the global budget of 100 failed logins per 5 minutes | 100 failed logins spread over 100 different emails from fresh addresses, then one more login attempt from a fresh address | the extra attempt is `429` `TOO_MANY_REQUESTS`; one log line records the budget being spent; no information about which emails exist is revealed | design §5.3, D-2 |
| TC-09 | AC-04 | IT | the budget is spent, and address X had a successful login less than 24 h ago | a correct login from address X | 200 and a session, i.e. known-good addresses are not locked out | D-2 |
| TC-10 | AC-05 | unit | no trusted proxy configured | a request with `X-Forwarded-For: 1.2.3.4` from socket address 10.0.0.5 | the key is 10.0.0.5 | design §5.4 |
| TC-11 | AC-05 | unit | trusted proxies `10.0.0.0/8` | a request from 10.0.0.5 with `X-Forwarded-For: 1.2.3.4, 10.0.0.9` | the key is 1.2.3.4 | design §5.4 |
| TC-12 | AC-06 | IT | a host and a pending guest in the host's game | the host approves the guest (200) | exactly one `audit` line with `action=ATTENDANCE_APPROVE`, the host's user id, the game id, the attendance id, `outcome=OK` and the request id of that call | design §5.5 |
| TC-13 | AC-06 | IT | a signed-in account that does not host the game | it calls a host mutation and gets 403 | one `audit` line with `outcome=DENIED`, the caller's user id and the game id; no state change | design §5.5, blueprint §15 |
| TC-14 | AC-06 | IT | a run that produces audit lines for every host mutation | the captured log output is asserted | no line contains a display name, email, band, token, cookie or client address | design §5.5, blueprint §7 |
| TC-15 | AC-07 | CI | a workflow line `uses: actions/checkout@v7` (temporary commit) | the `guards` job runs | the job fails and names the file and line; the commit is reverted afterwards | design §5.6 |
| TC-16 | AC-07 | CI | the feature branch pull request | CI runs | the "dependency scan" job ran, is green, and its action is pinned by a 40-character SHA | design §5.6 |
| TC-17 | AC-08 | local run | the digest-pinned images | `docker compose up --build -d` on WSL (and on the Mac if available) | every service healthy, the public page loads; `uname -m`, `docker version` and the result recorded per machine | `docker-crossplatform.md` |
| TC-18 | AC-09 | IT | the playmatch application role | it reads `playmatch.game`, then `auth.app_user` | the first succeeds; the second is refused by PostgreSQL (permission denied), and the same holds for each other service against a foreign schema | design §4, OD-39 |
| TC-19 | AC-09 | IT | the playmatch application role | `CREATE TABLE playmatch.x(…)` | refused; the same statement as `fc_playmatch_migrate` succeeds and is rolled back | design §4 |
| TC-20 | AC-10 | IT | a secret file at `/run/secrets/spring.datasource.password` with the right password and a wrong value in the environment variable | a service starts | it connects using the file value; with no file mounted it connects using the environment variable | design §5.7 |
| TC-21 | AC-10 | local run | a machine with no `.env` | `cp .env.example .env` then `docker compose up --build -d` | the stack is healthy with no extra step, demo login works, the §0 first run is unchanged | blueprint §0 |
| TC-22 | regression | pipeline | the whole repository on the feature branch | `scripts/precommit.sh` and the end-to-end smoke test run | `PIPELINE OK`; the smoke test passes with the same number of checks as before | precommit pipeline (`CLAUDE.md` 2026-11-16) |

## Files

Filled in while implementing (planned list is design.md §6, plus `.github/dependabot.yml`, `.github/workflows/ci.yml`,
`postgres/init/02-service-roles.sh`, `scripts/db-roles.sh`, `.env.example`, `compose.yaml`, `frontend/vite.config.ts`,
`frontend/src/api/errors.ts`, `frontend/src/copy/en.ts`).

| File | Added / changed | Why |
|---|---|---|
| `backend/services/gateway/src/main/java/com/faircourt/gateway/security/SecurityHeadersProperties.java` | added (T02) | `faircourt.security.hsts` and `trusted-proxies` |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/security/GatewaySecurityConfig.java` | changed (T02, T03, T08) | header set, no-store writer, rate-limit filter after the header writer |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/ratelimit/ClientAddress.java` | added (T05) | trusted-proxy rule, address truncation |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/ratelimit/RateLimiter.java` | added (T06) | fixed window, bounded LRU, injected Clock |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/ratelimit/RateLimitProperties.java` | added (T07) | the approved numbers as configuration |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/ratelimit/RateLimitFilter.java` | added (T08) | per-address groups, 429 + Retry-After |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/ratelimit/RateLimitConfig.java` | added (T07, T08) | beans for limiter and client address, enables the two properties records |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/ratelimit/GlobalLoginBudget.java` | added (T10) | global failed-login budget + known-good addresses (D-2) |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/account/AccountController.java` | changed (T10) | checks the budget before verification, counts failures, records successes; LoginThrottle untouched |
| `backend/services/gateway/src/main/resources/application.yaml` | changed (T02, T07) | defaults for hsts, trusted-proxies, rate limits |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/GatewayTestBase.java` | changed (T09) | raises the limits for the shared test gateway (many tests call from one address) |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/SecurityHeadersIT.java`, `SecurityHeadersHstsIT.java` | added (T04) | TC-01, TC-02, TC-03 |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/RateLimitIT.java` | added (T09) | TC-05, TC-06 (+ 429 headers part of TC-03) |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/BudgetTestBase.java`, `GlobalLoginBudgetIT.java`, `GlobalLoginBudgetKnownGoodIT.java` | added (T11) | TC-08, TC-09 |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/ratelimit/{ClientAddressTest,RateLimiterTest,GlobalLoginBudgetTest,MovableClock}.java` | added (T05, T06, T10) | TC-07, TC-10, TC-11, budget rules |

| `backend/libs/common-web/src/main/java/com/faircourt/common/audit/AuditLog.java` | added (T14) | audit line helper, logger `audit`, ids only; `Action` and `Outcome` enums |
| `backend/libs/common-web/src/test/java/com/faircourt/common/audit/AuditLogTest.java` | added (T14) | 9 unit tests on the line format and the outcome mapping |
| `backend/libs/common-web/src/test/java/com/faircourt/common/testsupport/AuditCapture.java` | added (T14) | captures the `audit` logger in tests (Logback list appender, no new dependency) |
| `backend/services/playmatch-service/.../game/CreateGameController.java`, `game/HostGameListingController.java`, `attendance/HostAttendanceController.java`, `match/HostMatchController.java`, `match/HostMatchLifecycleController.java`, `assessment/HostAssessmentController.java` | changed (T15) | one audit call per host mutation, around the transactional call |
| `backend/services/playmatch-service/.../match/MatchService.java` | changed (T15) | read-only `gameIdOf(matchId)` so the lifecycle routes can name the game in the audit line |
| `backend/services/player-service/.../assessment/HostAssessmentInternalController.java` | changed (T16) | audit line for a stored skill assessment |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/AuditLogIT.java` | added (T17) | TC-12, TC-13, TC-14 |
| `backend/services/player-service/src/test/java/com/faircourt/player/assessment/AuditLogIT.java` | added (T17) | OK line + no personal data |
| `frontend/vite.config.ts` | changed (T18) | `Content-Security-Policy-Report-Only` on the dev server and the same policy on `vite preview` (used for the production-build check) |
| `frontend/src/api/errors.ts`, `frontend/src/api/errors.test.ts` | changed / added (T19, T20) | own error kind for `TOO_MANY_REQUESTS` + its tests |
| `frontend/src/copy/en.ts` | changed (T19) | the approved new string `errors.tooManyRequests` |
| `frontend/src/components/ErrorBanner.tsx` and its call sites (public game, Find a game, home, host board, join, match review, my game, feedback, assess panel, create game) | changed (T19) | show the approved "too many requests" text for a 429 |
| `frontend/src/hooks/useAccount.ts` | changed (T19) | the error state carries the error value, so the account banners can show the right text |
| `.github/dependabot.yml` | added (T27) | weekly grouped updates for maven, npm, docker and github-actions |
| `.github/workflows/osv-scanner.yml` | added (T28) | OSV-Scanner reusable workflow pinned by commit SHA, pull requests + weekly |
| `.github/workflows/ci.yml` | changed (T29) | `guards` step: every action and reusable workflow pinned by a 40-character commit SHA |
| `postgres/init/02-service-roles.sh` | added (T21) | creates `fc_<svc>_migrate` / `fc_<svc>_app` with grants in `faircourt` and `faircourt_test`; idempotent, drops nothing |
| `scripts/db-roles.sh` | added (T21) | runs that script inside the running container for a database that already exists |

| `compose.yaml` | changed (T22, T26) | the eight `FC_*` passwords for the init script, per-service `SPRING_DATASOURCE_USERNAME` / `SPRING_FLYWAY_USER` and their passwords, `backend-test` passes the `FC_*` variables (D-6), postgres and mailpit images pinned by digest |
| `.env.example` | changed (T22) | the eight development-only role passwords with the usual warning |
| `backend/Dockerfile`, `frontend/Dockerfile` | changed (T26) | `eclipse-temurin` runtime and `node` pinned by multi-arch index digest (the Maven image already was) |
| `backend/services/{auth,player,playmatch,rating}-service/src/main/resources/application.yaml` | changed (T23, T25) | datasource user `fc_<svc>_app`, Flyway user `fc_<svc>_migrate`, `spring.config.import: optional:configtree:/run/secrets/`; schema settings unchanged |
| `backend/services/gateway/src/main/resources/application.yaml` | changed (T25) | the same config-tree import |
| `backend/services/{auth,player,playmatch,rating}-service/src/test/resources/config/application.yaml` | added (T24) | tests connect as the service's own roles (D-6) |
| `backend/libs/common-web/src/test/java/com/faircourt/common/testsupport/{DatabaseRoles,SecretFiles}.java` | added (T24, T25) | test helpers: connect as a role, read a property from a config tree |
| `backend/services/*/src/test/java/.../DatabaseRoleIT.java` | added (T24) | TC-18, TC-19 per service (5 tests each) |
| `backend/services/*/src/test/java/.../SecretFileIT.java` | added (T25) | TC-20 per service |

Deleted files: none (deletions need explicit owner consent).

## Commands executed

Only commands that were actually run, with their real result.

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-10 | WSL Ubuntu (via Windows host) | `docker compose run --rm --build backend-format` | PASS (formatted the new files) |
| 2026-12-10 | WSL Ubuntu | `docker compose --profile test run --rm --build backend-test mvn -B -pl services/gateway -am verify` (T02-T11) | PASS: BUILD SUCCESS; common-web 28 unit + 8 IT, gateway 31 unit + 150 IT, 0 failures

| 2026-12-10 | WSL Ubuntu | `docker compose --profile test run --rm --build backend-test mvn -B -pl services/playmatch-service,services/player-service -am verify` (T14-T17) | PASS: BUILD SUCCESS; common-web 37, matching 20, player-service 32, playmatch-service 220 tests, 0 failures |
| 2026-12-10 | WSL Ubuntu | `docker compose run --rm --no-deps frontend sh -c "npm run format:check && npm test && npm run build"` (T18-T20) | PASS: format clean, 12 files / 94 tests, build OK |
| 2026-12-10 | Windows, headless Chrome against the running stack | browser check of home (signed out and in), public game, host board, Find a game + map under the report-only CSP (T20, TC-04) | PASS: every page renders; the dev run shows only Vite's own dev inline script and styles as violations |
| 2026-12-10 | WSL Ubuntu, throwaway preview container (removed afterwards) | `npm run build` + `npm run preview` with the same CSP, same pages in headless Chrome | PASS: **0 CSP violations** in the production build; also 0 with `style-src 'self'` alone, noted for a later tightening |
| 2026-12-10 | Windows (git bash) | SHA-pin guard run against the repository, then against a copy with `uses: actions/checkout@v7` added (TC-15) | PASS: OK on the real workflows, FAIL with the unpinned line, as intended |
| 2026-12-10 | WSL Ubuntu | `docker buildx imagetools inspect <image>:<tag>` for the four base images (T26) | PASS, index digests used for the pins: `postgres:18.6-alpine3.24` → `sha256:9ba53c7d41ea093baf5c1ba635ba5434c4f979880527d49bb7d9237d3193085b`; `axllent/mailpit:v1.33.1` → `sha256:aef2aacc11f075ec0fb6874275ee4a421e688e11a96ebb296134d1735c7761ce`; `node:24.22.2-alpine3.24` → `sha256:a34ab6d7f6f4813f4d0c5469d74685604b962fbdbf5793a7bc7b4998ecb867c8`; `eclipse-temurin:25.0.5_8-jre-noble` → `sha256:23481dc33a759b79d62814ceb1ec27a0d1a84da9d7aab0609577427176fbb1b7` (each line is the `MediaType: …image.index` entry, so both machines resolve it) |
| 2026-12-10 | Windows (web lookup, not a local command) | OSV-Scanner action version and commit SHA (T28) | Release page and tag page of `google/osv-scanner-action` read on 2026-12-10: newest stable release `v2.7.1`, tag points at commit `32d3cd482bdadfb38b186c0ad1b031902d55d932`. `NOT VERIFIED` by a local `git ls-remote`; the first CI run on the pull request is what proves the pin resolves |
| 2026-12-10 | WSL Ubuntu | `./scripts/db-roles.sh` (first run, then a second run to check it is idempotent) (T21) | PASS both times: 8 roles created, schema/table/sequence ownership moved to the migrate roles, grants and default privileges set, `REVOKE … FROM PUBLIC` applied; nothing dropped |
| 2026-12-10 | WSL Ubuntu | `docker compose up -d --build` with the digest-pinned images, then `docker compose ps` (T26, TC-17) | PASS: all 8 containers healthy; each service holds its connections as its own `fc_<svc>_app` role; Flyway reports "up to date" on all four schemas |
| 2026-12-10 | WSL Ubuntu, throwaway container from the pinned postgres digest | init script on a brand-new data directory, then role checks (part of TC-21) | PASS: roles created, migrate role can create, app role gets "permission denied for schema auth" |
| 2026-12-10 | WSL Ubuntu | `docker compose --profile test run --rm --build backend-test mvn -B clean verify` (whole backend) | PASS: BUILD SUCCESS; gateway 37 IT, auth 50, player 40, playmatch 228, rating 29, common-web 152 unit, spotless:check included |
| 2026-12-10 | WSL Ubuntu | `./scripts/precommit.sh` (T31) | PASS: `PIPELINE OK` |
| 2026-12-10 | WSL Ubuntu | `docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify` (T31) | PASS: 12 tests, 0 failures, against the running stack with the new roles, rate limits and audit log |
| 2026-12-10 | WSL Ubuntu | `curl -i http://localhost:9090/api/v1/auth/csrf` (AC-01 on the running stack) | PASS: `X-Content-Type-Options`, `X-Frame-Options: DENY`, the API CSP, `Referrer-Policy: no-referrer`, COOP, CORP, `Permissions-Policy`, `Cache-Control: no-store`; no HSTS (flag off, as designed) |
| 2026-12-10 | WSL Ubuntu | 12 × `POST /api/v1/auth/password/forgot` from one address (AC-03 on the running stack) | PASS: requests 1–10 answered 403 (CSRF, as expected), 11 and 12 answered `429` with `Retry-After: 60`, body `{"code":"TOO_MANY_REQUESTS",…}` and the security headers |
| 2026-12-10 | WSL Ubuntu | `docker compose logs playmatch-service | grep audit` after the end-to-end run (AC-06 on the running stack) | PASS: lines such as `action=MATCH_CONFIRM actor=… game=… target=… outcome=OK`, plus `DENIED` lines for the intruder account and a `CONFLICT` line; ids only |

**Database roles and first run (T21-T26)**

15. The two role files are shell scripts (`postgres/init/02-service-roles.sh`, `scripts/db-roles.sh`), not the `.sql` names in design §4: the passwords come from the environment, which a plain `.sql` file in the Postgres init folder cannot read.
16. `scripts/db-roles.sh` changes **existing** database objects on a machine that already has data: it moves ownership of each service schema and of its tables, sequences and views from `faircourt` to `fc_<svc>_migrate`, and applies `REVOKE ALL ON DATABASE … FROM PUBLIC` / `REVOKE CREATE ON SCHEMA public FROM PUBLIC`. Nothing is dropped, the `faircourt` superuser keeps every right, and the rollback stays "put the old user name back in `compose.yaml`". Run on this machine 2026-12-10 (twice, idempotent).
17. `compose.yaml` requires the eight `FC_*_PASSWORD` variables (`${…:?}`), so a machine with an `.env` written before this feature gets a clear error from `docker compose up` until the keys are copied from `.env.example`, and a machine with an existing database additionally needs one `./scripts/db-roles.sh` run. A fresh `cp .env.example .env` is unaffected.
18. The per-service test configuration lives in `src/test/resources/config/application.yaml` and reads the `FC_*` passwords from the environment; that is how decision D-6 (tests run under the service roles) is implemented.
19. `SecretFileIT` in the five services is named `*IT` but runs without the `@IntegrationTest` annotation and without a database, because it only checks property resolution. TC-20 is therefore covered at Spring-configuration level, not by starting a service with a real mounted secret file.
| 2026-12-10 | WSL Ubuntu | review fixes: `docker compose --profile test run --rm --build backend-test mvn -B -pl services/gateway -am clean verify`, four runs in a row | PASS each time: 156 gateway integration tests + 37 / 8 / 32 unit tests, 0 failures |
| 2026-12-10 | WSL Ubuntu | live re-check of the rate-limit path spellings before and after the `RequestPath` fix | Before: `/api/v1/auth/login/` got 12 × 403 and never a 429 (wide group); `%6Cogin` and `%61uth` were already limited correctly. After: every spelling answers 403 ten times, then `429` |
| 2026-12-10 | WSL Ubuntu | `./scripts/db-roles.sh` after the grant fix, then `psql` checks | PASS: default privileges are schema-bound only, `has_database_privilege(fc_*_migrate, 'faircourt', 'CREATE')` is false, `create schema` as `fc_auth_migrate` → "permission denied for database faircourt", app role still reads its own schema and is refused on the others |
| 2026-12-10 | WSL Ubuntu | `docker compose --profile test run --rm --build backend-test mvn -B clean verify` (whole backend, after all review fixes) | PASS: common-web 37 + 8, matching 20 + 32, gateway 156, auth-service 12 + 51, player-service 8 + 40, playmatch-service 21 + 228, rating-service 2 + 29, 0 failures |
| 2026-12-10 | WSL Ubuntu | `./scripts/precommit.sh` (final) | PASS: `PIPELINE OK` |
| 2026-12-10 | WSL Ubuntu | `docker compose up -d --build` then `docker compose --profile test run --rm backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify` (final) | PASS: 8 containers healthy, end-to-end 12 tests, 0 failures; each service holds its connections as its own `fc_<svc>_app` role |
| 2026-12-10 | WSL Ubuntu | final live checks: trailing-slash login path, `/actuator/health`, `pg_stat_activity` | PASS: 403 ×10 then `429` ×2; health `UP`; 10 connections each as `fc_auth_app`, `fc_player_app`, `fc_playmatch_app`, `fc_rating_app` |

**Review fixes (2026-12-10)**

20. The password-verification cap is implemented as auth-service answering `503` itself after `faircourt.verify.max-wait` (2 s), which the gateway maps through its existing "5xx from auth-service" path. Design §5.3 described it as the gateway's timeout answering; the visible result is the same `503`, but the wait is bounded by the service's own setting, not by the gateway's 5 s read timeout. The cap is covered by unit tests on the verification service, not by an HTTP test of `/internal/v1/auth/verify` under overload.
21. The privacy review's "raw URI" finding did not hold as written: percent-encoded spellings were already limited correctly. The real gap was the trailing slash; both filters now use one shared `RequestPath` helper (decode, collapse repeated slashes, clean dot segments, strip a trailing slash).
22. The schemas are now created by the role script instead of by Flyway on first start, so the default privileges can be schema-bound and no migration role needs `CREATE` on the database. Consequence recorded here: a machine whose `faircourt_test` schemas were dropped by an older test run needs one more `./scripts/db-roles.sh` run.
23. The two new rate-limit integration tests import a frozen `Clock` so a window cannot roll mid-test. The reported flakiness could not be reproduced (6 targeted runs and 4 full gateway runs all passed), and the most likely cause — two `clean verify` containers sharing the bind-mounted `target` directory at the same time — is not removed by the frozen clock. Do not run two backend-test containers on this repository at once.

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | Security headers on success and error answers | `PASS` | `SecurityHeadersIT`, `SecurityHeadersHstsIT` (TC-01…TC-03) + `curl -i` on the running gateway, 2026-12-10 |
| AC-02 | App CSP report-only, no page-breaking violation | `PASS` | Headless-Chrome check of home, public game, host board, Find a game + map, 2026-12-10: every page renders; the production build reports **0 violations** (the dev run only reports Vite's own dev inline script and styles) |
| AC-03 | Per-address rate limit answers 429 with `Retry-After` | `PASS` | `RateLimitIT` (TC-05, TC-06, plus every spelling of the login path and the log-line check), `RateLimiterTest` (TC-07), `DefaultClientAddressIT` + the live checks on `/auth/password/forgot` and the trailing-slash login path, 2026-12-10 |
| AC-04 | Global failed-login budget, known-good addresses spared | `PASS` | `GlobalLoginBudgetIT` (TC-08), `GlobalLoginBudgetKnownGoodIT` (TC-09), `GlobalLoginBudgetTest` (the 24 h rule, movable clock). The password-verification cap of L-26 is covered by `AccountVerifyConcurrencyTest` (4 unit tests) |
| AC-05 | Forwarded client address only from a trusted proxy | `PASS` (unit level) | `ClientAddressTest` (TC-10, TC-11). `NOT VERIFIED`: behaviour behind a real reverse proxy — there is none yet (it comes with Staging deployment, L-32) |
| AC-06 | One audit line per host action, ids only | `PASS` | `AuditLogIT` in playmatch-service (TC-12, TC-13, TC-14) and player-service, `AuditLogTest` + the audit lines of the end-to-end run in the real stack, 2026-12-10 |
| AC-07 | CI: SHA-pin guard and dependency scan | `PASS` (guard), `NOT VERIFIED` (scan) | The guard was run both ways locally (TC-15): clean on the real workflows, failing on an injected `actions/checkout@v7`. The OSV-Scanner job (TC-16) has not run yet — it runs when the pull request is opened |
| AC-08 | Base images pinned by digest, stack healthy | `PASS` on WSL | `docker buildx imagetools inspect` for all four images; `docker compose up -d --build` → 8 containers healthy. `NOT VERIFIED` on the Mac (not run there) |
| AC-09 | One database role per service, foreign schema refused | `PASS` | `DatabaseRoleIT` in all four services (own schema read/write OK, each other schema "permission denied", `CREATE TABLE` refused for the app role and allowed for the migrate role, and a migration role cannot create a schema anywhere else) + the `psql` checks on the running stack, 2026-12-10 |
| AC-10 | Secrets from files, §0 first run unchanged | `PASS` (Spring level) | `SecretFileIT` in all five services: the config tree import is present, a file value wins, the environment value is used when no file is mounted. `NOT VERIFIED`: a real Docker secret file mounted in a running container and the trailing-newline behaviour; a clean-machine first run on a brand-new volume (the init script itself was proven in a throwaway container) |

## Risks and stop rules for the build loop

- If the app cannot run without `style-src 'unsafe-inline'`, keep the approved value and record why (design §5.2).
- If `scripts/db-roles.sql` would need to drop or recreate anything on an existing database, **stop and ask the owner**
  (hard rule 3); the script is written so that it only adds.
- If OSV-Scanner reports a vulnerability in a pinned framework version, do not upgrade: report it, because every
  version change needs owner approval.
- If the per-service roles break the existing integration tests in a way that needs a design change (for example a test
  that reads two schemas), stop and ask instead of widening a grant.

## Deviations from the design

Reported for the owner's Gate 3 review; none of them changes behaviour the owner approved.

**Gateway (T02-T11)**

1. The property is `faircourt.security.trusted-proxies` (design §5.4 wrote `faircourt.trusted-proxies`; §6 and the task list wrote the longer name).
2. The "known-good address" set of the login budget (D-2) is keyed on the truncated address, so one successful login spares its whole /24 while the budget is spent. This follows the privacy rule in §5.3 that only truncated addresses are kept.
3. `GatewayTestBase` gives the shared test gateway very high limits; otherwise every existing gateway test would hit the 10-per-minute authentication limit from one address.
4. When every entry of `X-Forwarded-For` is a trusted proxy, or an entry is unreadable, `ClientAddress` falls back to the socket address (fails closed, towards one shared key). The design did not say what to do here.

**Audit log (T14-T17)**

5. Reject and "mark as left" both arrive as the same `PATCH state=LEFT` and share one action `ATTENDANCE_LEAVE`; telling them apart would need an extra read and a race.
6. The skill assessment's `OK` line is written in player-service (which stores it); playmatch-service logs only `DENIED` / `CONFLICT` for that route, so one action does not produce two `OK` lines.
7. Only host mutations and their 403 / 409 outcomes are audited; 400, 401, 404 and 503 are not. A repeated "change to the same state" answers 200 and is audited as `OK` although nothing was written.
8. The lifecycle routes (start / finish / cancel) do one extra read-only query to find the game id for the line.

**Frontend (T18-T20)**

9. `img-src` uses the exact host `https://tile.openstreetmap.org` and keeps `data:` - measured: the wildcard form in the design text does not match the bare host, and Leaflet's empty-tile placeholder is a `data:` GIF. The design §5.2 text was corrected on 2026-12-10.
10. `vite.config.ts` also sets the policy for `vite preview`; that is how the production build was checked.
11. The dev server reports Vite's own inline script and styles as violations; the production build reports none. Enforcement therefore belongs on the built app (the proxy, L-32), never on `vite dev`.

**CI (T27-T29)**

12. The dependency scan is its own workflow file (`osv-scanner.yml`), not a job inside `ci.yml`: the weekly schedule would otherwise rerun the whole backend and frontend build.
13. The scan is pinned by **commit SHA** although the upstream documentation only shows tag pinning, and `upload-sarif: false` is set, so nothing is written to the Security tab and the scan behaves the same on a private repository. A finding shows as a failed job plus the scanner output.
    - **Correction 2026-12-16:** the sentence that followed from this, "it therefore needs no `security-events: write` permission", was wrong, and the workflow never ran because of it: every run from 2026-12-10 to 2026-12-16 ended in `startup_failure`. GitHub compares the permissions a called workflow's job *declares* with the permissions the caller grants, before any input is evaluated, so the declared `actions: read`, `contents: read` and `security-events: write` of `osv-scanner-reusable.yml` must all be granted by the caller even though `upload-sarif: false` skips the step that would use them. The caller's `scan` job now grants all three; the top-level default stays `contents: read`.
14. `fail-on-vuln: true` fails on any known vulnerability, not only on ones with a fix available (the documented inputs have no "fixable only" switch).
