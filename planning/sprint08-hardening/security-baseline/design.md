# F27 design — Security baseline

Status: `APPROVED` (2026-12-10, by owner: "duyệt hết như đề xuất" — every recommendation, D-1…D-7 as recommended)

## 1. Summary

The application is finished as an MVP and runs only on the two development machines. Before it is put on a server
(step 3, Staging deployment), this feature closes the gaps that are cheap now and expensive later:

1. hardened response headers at the gateway, and one written Content-Security-Policy for the web app;
2. rate limiting in the gateway: per client address on the anonymous routes, plus a global failed-login budget that
   covers password spraying across many emails (absorbs L-26), and a cap on concurrent password checks in auth-service;
3. a trusted-proxy rule, so a forwarded client address is believed only when it comes from our own proxy;
4. an audit line for every host action;
5. supply-chain checks in CI: Dependabot, a dependency scan, a guard that every action is pinned by commit SHA, and
   base images pinned by digest;
6. secrets readable from files (Docker secrets) instead of only environment variables;
7. one database role per service with a separate migration role (OD-39), replacing the shared user of AD-12.

Nothing in the product behaviour changes. The only visible difference is `429` answers for abusive request rates.

Reusable pieces this feature adds: `RateLimiter` + `RateLimitFilter` and `ClientAddress` in the gateway, `AuditLog` in
`common-web`, a security-headers configuration block, and two SQL scripts for database roles.

Pieces it reuses: `LoginThrottle` (per-email lock, Account login), `ErrorCode.TOO_MANY_REQUESTS` (already exists, with
`Retry-After`), `RequestIdFilter` (request id in every log line), `HeaderSanitizer` (the gateway already strips client
identity headers), `GatewayAccessMatrixIT` and the per-service `AccessMatrixIT`.

### What changes, in one view

| Area | Now | After | Why |
|---|---|---|---|
| Response headers | Spring Security defaults only | Explicit header set, plus a written CSP for the app | The browser is told what the app may load and that the app may not be framed |
| Request rate | Only a per-email login lock | Per address on anonymous routes + global failed-login budget + concurrency cap on password checks | One address, or one password tried against thousands of emails, no longer runs unlimited |
| Client address | `request.getRemoteAddr()`, no proxy rule | Forwarded headers accepted only from configured proxy addresses | Behind a proxy the limits must key on the real client, and a client must not be able to fake it |
| Host actions | Ordinary application logs | One audit line per host mutation | After an incident it is possible to say who changed what |
| Dependencies | Pinned, never scanned | Dependabot + dependency scan + SHA/digest pins enforced | A known vulnerable library or a hijacked action is noticed |
| Database access | One shared user, boundary enforced by tests | One role per service, boundary enforced by grants | A broken-into service cannot read another schema |
| Secrets | Environment variables only | Also from files, environment still works | A deployed secret is not visible in `docker inspect` or the process environment |

## 2. References

- Blueprint §0: "Keep player data private and host mutations host-only, even if a shortcut would make the demo easier";
  CSRF stays enabled; the cookie `Secure` flag comes from `COOKIE_SECURE`.
- Blueprint §13: error body `{"code","message","requestId"}`; §15: route rule first, ownership check in the service.
- Blueprint §7, §12: store only necessary personal data; schema and constraints.
- `.claude/rules/privacy-auth.md` (identity, cookies, CSRF), `.claude/rules/backend-db.md` (migrations, database),
  `.claude/rules/docker-crossplatform.md` (both machines, multi-arch images).
- ROADMAP L-31 (this item), L-26 (absorbed), L-01 (pilot gate), OD-39 (one database user per service), AD-12 (shared
  user, revised by this design), AD-14 (gateway is the only browser-facing component).
- Local research report "Bảo mật và triển khai FairCourt" (2026-12-10, `docs/reports/`, not in git). Items marked
  unverified there stay unverified here. The OWASP ASVS 5.0 level-1 target named in L-31 is used as a direction only:
  this design does not claim conformance and cites no ASVS control number.

## 3. API contract

No new route, no new error code, no change to any response body of an existing route.

| Item | Value |
|---|---|
| Routes affected | every route the gateway serves (headers); the limited groups in §5.3 (rate limit) |
| Caller | unchanged per route |
| Identity source | unchanged (account session / guest cookie / identity token) |
| Access check | unchanged |
| New answer | `429` with body `{"code":"TOO_MANY_REQUESTS","message":"Too many attempts. Try again later.","requestId":"…"}` and header `Retry-After: <seconds>` — the same shape the login throttle already returns |
| New response headers | §5.1 |
| Errors | unchanged, plus `429` on the limited groups |

Internal routes (`/internal/v1/**`) are not rate limited: they are reachable only inside the Compose network, and a
limit there would turn a traffic spike into a broken feature.

## 4. Data and transactions

- No new table, no new Flyway migration, no change to any entity.
- Database roles are cluster objects, not schema objects, so they are **not** created by Flyway (a Flyway migration
  runs inside one service's schema and would need rights that service must not have). They come from two SQL files:
  - `postgres/init/02-service-roles.sql` — runs only when the Postgres volume is created for the first time (official
    image behaviour), like the existing `01-create-test-db.sql`;
  - `scripts/db-roles.sql` — the same statements written idempotently, for a database that already exists. The owner
    runs it once per machine. **Nothing is dropped**: the existing `faircourt` user keeps its rights, so the rollback
    is "put the old `SPRING_DATASOURCE_USERNAME` back".
- Grants per service `<svc>` in {auth, player, playmatch, rating}, following OD-39 (two roles, see D-5):
  - `fc_<svc>_migrate`: owner of schema `<svc>`, may create and change objects there; used only by Flyway
    (`spring.flyway.user` / `spring.flyway.password`);
  - `fc_<svc>_app`: `USAGE` on schema `<svc>`, `SELECT, INSERT, UPDATE, DELETE` on its tables and `USAGE` on its
    sequences (kept in place with `ALTER DEFAULT PRIVILEGES FOR ROLE fc_<svc>_migrate IN SCHEMA <svc>`), and nothing
    anywhere else; used by the datasource at runtime;
  - `REVOKE CREATE ON SCHEMA public FROM PUBLIC;` and `REVOKE ALL ON DATABASE faircourt FROM PUBLIC;` so a new role
    starts with no rights at all.
- Transactions are untouched: this feature adds no write path.

## 5. Domain rules and technical design

### 5.1 Response headers (gateway)

Set in `GatewaySecurityConfig` through Spring Security's headers configuration, so every answer carries them,
including the error answers written by `JsonSecurityHandlers`.

| Header | Value | Note |
|---|---|---|
| `X-Content-Type-Options` | `nosniff` | Spring default, kept explicit |
| `Referrer-Policy` | `no-referrer` | matches the app-wide rule recorded with the Game map decision (OD-31) |
| `Cross-Origin-Opener-Policy` | `same-origin` | |
| `Cross-Origin-Resource-Policy` | `same-origin` | the API is only for our own page |
| `Permissions-Policy` | `geolocation=(self), camera=(), microphone=(), payment=(), usb=(), interest-cohort=()` | `geolocation=(self)` because "Use my location" on Find a game asks the browser for the position |
| `Content-Security-Policy` (API answers) | `default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'` | an API answer must never be framed or load anything |
| `Cache-Control` | `no-store` on every `/api/**` answer | login already does this; extended to all API answers so no proxy or browser keeps another player's data |
| `Strict-Transport-Security` | `max-age=31536000; includeSubDomains` | only when `faircourt.security.hsts=true` (new setting, default `false`): browsers ignore HSTS over plain HTTP, and it would be wrong on `localhost` |

`X-Frame-Options` is not added separately: `frame-ancestors` in the CSP covers it. (Whether Spring Security still sets
`X-Frame-Options: DENY` by default in this version is not verified; if it does, it is kept — it is harmless.)

### 5.2 Content-Security-Policy for the web app

The HTML page is served by the Vite dev server locally and by the reverse proxy on a server (L-32), not by the gateway.
So the policy is **written here** and applied in two places:

- locally: `server.headers` in `frontend/vite.config.ts`, so it can be seen and tested now;
- on a server: the same text in the proxy configuration, as an input to the Staging deployment design.

Proposed policy, report-only first (`Content-Security-Policy-Report-Only`), enforced after it has been clean locally and
on staging (the switch is one configuration value, no code change):

```text
default-src 'self';
script-src 'self';
style-src 'self' 'unsafe-inline';
img-src 'self' data: https://tile.openstreetmap.org;
font-src 'self';
connect-src 'self';
object-src 'none';
base-uri 'none';
form-action 'self';
frame-ancestors 'none'
```

Notes and risks:

- `style-src 'unsafe-inline'` is proposed because Leaflet writes inline styles on map elements (OD-30: Leaflet is used
  directly). Whether the app works without it is **not verified**; the implementation tries the stricter value first and
  records the result. Removing it later is a one-line change.
- `img-src` allows the OpenStreetMap tile host approved in OD-31 and `data:`. **Corrected during implementation
  (2026-12-10, measured in the browser):** the app's tile URL is the bare host `https://tile.openstreetmap.org`, which
  `https://*.tile.openstreetmap.org` does not match, so the exact host is used; `data:` is needed because Leaflet's
  placeholder for an empty tile is a `data:` GIF (about 12 violations without it). The same corrected text is what
  the proxy configuration in L-32 has to use.
- No report endpoint is added: report-only violations are read in the browser console during the checks. A report
  collector would be a new service and is out of scope.
- Fonts are bundled (`@fontsource/inter`), so no font host is allowed.

### 5.3 Rate limiting (gateway)

New `RateLimiter` (pure, unit-testable) and `RateLimitFilter` (runs after `RequestIdFilter`, before authentication), in
`com.faircourt.gateway.ratelimit`. Fixed-window counters per key in a bounded LRU map, the same shape as the existing
`LoginThrottle`: in memory, one gateway instance in the pilot, cleared by a restart. No new dependency.

Groups (the numbers are D-3; they are configuration values, not constants in code):

| Group | Key | Proposed limit | Routes |
|---|---|---|---|
| Authentication writes | client address | 10 per minute | `POST /api/v1/auth/login`, `/auth/password/forgot`, `/auth/password/reset` |
| Guest check-in | client address | 10 per minute | `POST /api/v1/public/games/*/guests` |
| Public reads | client address | 120 per minute | every `PUBLIC` route in the gateway route table |
| Everything else | client address | 300 per minute | all remaining routes, signed-in callers included |
| Global failed logins | one global counter | 100 failures per 5 minutes | `POST /api/v1/auth/login` (shape in D-2) |

Rules:

- The limit is checked before the body is read and before any password is verified.
- Over the limit: `ApiException(TOO_MANY_REQUESTS)` with `Retry-After` = seconds until the window ends, and one log line
  with the group, the key kind (`ip` or `global`) and the request id. The address in that log line is **truncated**
  (IPv4 to /24, IPv6 to /48) and the email is never logged, so the log holds no more personal data than needed (§7).
- The per-email `LoginThrottle` stays exactly as it is; the new limits sit in front of it.
- auth-service gets a semaphore around password verification (proposed 8 concurrent, configurable). When it is full the
  request waits a short time and then the gateway's existing timeout path answers `503`. This is the second half of
  L-26: a flood of password checks must not use all threads and all CPU.

Known limits, written down so they are not discovered later: an attacker with many addresses is not stopped by a
per-address limit (the proxy-level limit in L-32 and the abuse controls of L-33 are the answer); a global budget can be
used to annoy everyone, which is what D-2 is about; with more than one gateway instance each instance counts for itself.

### 5.4 Trusted client address

- New `ClientAddress` helper: it returns the socket address, unless the socket address is inside
  `faircourt.trusted-proxies` (a comma-separated list of CIDR ranges, default empty), in which case it takes the last
  address in `X-Forwarded-For` that is not itself a trusted proxy.
- Tomcat's own `server.forward-headers-strategy` is deliberately **not** switched on at the same time: one place decides
  the client address, so there is no second, differently configured path. (If the implementation finds the framework
  setting is needed for correct cookie handling behind the proxy, that is a design change and comes back to the owner.)
- Services never read client addresses: the gateway is the only browser-facing component (AD-14).
- Local default (no trusted proxy): a forwarded header is ignored, so nobody can fake an address to escape a limit.

### 5.5 Audit log of host actions

- New `AuditLog` helper in `common-web` (logger name `audit`), one line per host mutation:
  `action=<ACTION> actor=<userId> game=<gameId> target=<id|-> outcome=<OK|DENIED|CONFLICT> requestId=<id>`.
- The fields are ids and enum values only: no name, email, display name, band, token, cookie or address.
- Call sites (every host mutation that exists today): create game, change listing, approve / reject / mark-left
  attendance, confirm / start / finish / cancel match, host skill assessment. A refused attempt
  (`AccessPolicy.requireHost` failing) is logged with `outcome=DENIED`, because that is the interesting one.
- Written as a log line, not a table (D-4): no new table and no new retention duty; on a server the container logs are
  collected anyway, and L-32 decides retention.

### 5.6 CI and supply chain

- `.github/dependabot.yml`: ecosystems `maven` (`/backend`), `npm` (`/frontend`), `docker` (`/backend`, `/frontend`)
  and `github-actions` (`/`); weekly; patch and minor updates grouped per ecosystem so the owner gets few pull requests.
  Dependabot only opens pull requests: CI says whether they are green, and the owner merges. A version change still
  needs owner approval (`CLAUDE.md`).
- New CI job "dependency scan": OSV-Scanner over the repository (it reads `pom.xml` and `package-lock.json`), on pull
  requests and on a weekly schedule, failing when a known vulnerability has a fix available. The exact action and its
  commit SHA are looked up and recorded in `implement.md` at implementation time — **no version or SHA is invented in
  this design**. Adding this action needs the same owner approval as the two CI actions approved on 2026-12-02.
- New step in the existing `guards` job: fail if any `uses:` line under `.github/workflows/` is not pinned to a
  40-character commit SHA (the three actions used today already are).
- Base images pinned by digest: `postgres:18.6-alpine3.24`, `axllent/mailpit:v1.33.1` and `node:24.22.2-alpine3.24`
  (the Maven image already is). The digest used is the **multi-arch index digest** from
  `docker buildx imagetools inspect <image>:<tag>`, so both machines keep working, and the output is recorded in
  `implement.md` (`docker-crossplatform.md`). Tag and digest are written together (`image:tag@sha256:…`) so the tag
  stays readable.
- CI secrets stay as they are: the run copies `.env.example` and the workflow keeps `permissions: contents: read`.

### 5.7 Secrets from files

- Each service's `application.yaml` gets `spring.config.import: "optional:configtree:/run/secrets/"`, so a file
  `/run/secrets/spring.datasource.password` becomes the property `spring.datasource.password`.
- Nothing becomes required: with no files mounted the environment variables keep working, and the §0 first run
  (`cp .env.example .env` then `docker compose up --build -d`) is unchanged. `compose.yaml` is not changed by this item;
  the deployed Compose file (L-32) mounts the secret files.
- Secrets handled this way: database passwords (§4), `INTERNAL_TOKEN_SECRET` and `MAIL_PASSWORD`.

### 5.8 Database roles (OD-39, revises AD-12)

- `compose.yaml` passes `SPRING_DATASOURCE_USERNAME: fc_<svc>_app` with its password per service, plus
  `SPRING_FLYWAY_USER: fc_<svc>_migrate` with its password. Local passwords come from `.env`; `.env.example` gets
  development-only values with the usual warning. Deployed passwords come from secret files (§5.7).
- AD-12 is updated in `planning/architecture/decisions.md`: "one shared DB user" becomes "one application role and one
  migration role per service; the schema boundary is enforced by grants **and** by the existing boundary tests".
- The existing `faircourt` user stays; what `backend-test` uses depends on D-6.

## 6. Backend components

| File | New/changed | Pattern | Notes |
|---|---|---|---|
| `gateway/security/GatewaySecurityConfig.java` | changed | configuration | header set (§5.1); registers the rate-limit filter |
| `gateway/security/SecurityHeadersProperties.java` | new | `@ConfigurationProperties` | `hsts`, `trusted-proxies` |
| `gateway/ratelimit/RateLimiter.java` | new | pure component | fixed window, bounded LRU map, `Clock` injected |
| `gateway/ratelimit/RateLimitFilter.java` | new | `OncePerRequestFilter` | picks the group by path, answers `429` + `Retry-After` |
| `gateway/ratelimit/RateLimitProperties.java` | new | `@ConfigurationProperties` | the numbers in §5.3 |
| `gateway/ratelimit/ClientAddress.java` | new | pure helper | trusted-proxy rule (§5.4) |
| `gateway/account/AccountController.java` | changed | controller | counts a failed login into the global budget |
| `common-web/.../AuditLog.java` | new | helper | one audit line, ids only |
| auth-service password verification (class name decided in `implement.md`) | new | component | semaphore around the password check |
| host controllers/services in `playmatch-service` and `player-service` | changed | controller / service | one `AuditLog` call per mutation |
| `*/src/main/resources/application.yaml` | changed | configuration | `spring.config.import` config tree; Flyway user |
| `postgres/init/02-service-roles.sql`, `scripts/db-roles.sql` | new | SQL | roles and grants (§4) |
| `.github/dependabot.yml`, `.github/workflows/ci.yml` | new / changed | CI | §5.6 |
| `backend/Dockerfile`, `frontend/Dockerfile`, `compose.yaml` | changed | build | image digests, per-service DB user |
| `frontend/vite.config.ts` | changed | configuration | CSP report-only locally (§5.2) |

## 7. Frontend

Almost nothing changes. The app only has to handle a `429` on routes where it could not happen before.

- Route and data request: unchanged.
- Components: unchanged; no new component, no new route, no layout change.
- `src/api/errors.ts`: map `TOO_MANY_REQUESTS` to its own error kind (today only the login screen knows this code).
- States: `useAsync` and `useMutation` consumers show the "too many requests" text instead of the generic error text;
  `loading / success / empty / error` and `idle / saving / success / conflict / error` stay as they are.
- Layout at 320–767px and 768px+: unchanged.

### Copy

| Key | Text | Source (§ quote) or NEW | Approved |
|---|---|---|---|
| `errors.tooManyAttempts` | "Too many attempts. Try again later." | existing (`copy/en.ts`, login) | yes (Account login) |
| `errors.tooManyRequests` | "Too many requests. Wait a moment and try again." | NEW (D-7: or reuse the existing line everywhere) | no — Gate 1 |

## 8. Security and privacy checklist

- [x] Identity derived from principal / guest cookie only — unchanged; no new identity path.
- [x] Service-level ownership check for host routes — unchanged; refused attempts are now also audited.
- [x] Response contains only allowlisted fields for its audience — no response body changes.
- [x] CSRF on for writes; no CORS changes — the rate-limit filter adds no exemption.
- [x] No secrets or personal data in logs or error messages — audit lines carry ids only; rate-limit lines carry a
      truncated address and never an email; the `429` body is the generic text.
- [x] The new headers only restrict (`Referrer-Policy`, `Permissions-Policy`, CSP); nothing is loosened.
- [x] Database roles only reduce rights; no role gains access to another schema.

## 9. Test plan

| TC | Covers | Case (given / when / then) | Layer |
|---|---|---|---|
| TC-01 | AC-01 | given the gateway, when any API route answers, then every header in §5.1 is present with the agreed value | IT |
| TC-02 | AC-01 | given `faircourt.security.hsts=false`, when a route answers, then there is no `Strict-Transport-Security` header; with `true`, then the header is present | IT |
| TC-03 | AC-01 | given an error answer (401, 404, 429), when it is written, then it carries the same headers and `Cache-Control: no-store` | IT |
| TC-04 | AC-02 | given the local stack, when home, public game, host board and map are opened, then the browser reports no CSP violation that breaks a page (report-only) | browser check |
| TC-05 | AC-03 | given the authentication group limit, when one more request than allowed comes from one address, then the last is `429` with `Retry-After` and the `TOO_MANY_REQUESTS` body | IT |
| TC-06 | AC-03 | given one address is limited, when another address calls the same route, then it is served normally | IT |
| TC-07 | AC-03 | given a limited caller, when the window passes, then the caller is served again | unit (`RateLimiter` with a test `Clock`) |
| TC-08 | AC-04 | given failed logins for many different emails, when the global budget is spent, then further logins answer `429` per D-2 and one log line records it | IT |
| TC-09 | AC-04 | given the global budget is spent, when D-2's rule allows it, then a correct login still succeeds | IT |
| TC-10 | AC-05 | given no trusted proxy, when a request carries `X-Forwarded-For`, then the socket address is used for the limit | unit |
| TC-11 | AC-05 | given the socket address is a trusted proxy, when a request carries two forwarded addresses, then the client one is used | unit |
| TC-12 | AC-06 | given a host approves a player, when the request succeeds, then exactly one audit line with action, actor, game, target, `OK` and the request id is written | IT |
| TC-13 | AC-06 | given another account calls a host route, when it is refused with 403, then one audit line with `outcome=DENIED` is written | IT |
| TC-14 | AC-06 | given any audit line, then it contains no name, email, token or cookie (assertion on the captured output) | IT |
| TC-15 | AC-07 | given a workflow using an unpinned action, when the guards job runs, then it fails | CI (temporary commit on the branch, reverted) |
| TC-16 | AC-07 | given the pull request, when CI runs, then the dependency-scan job ran and is green | CI run |
| TC-17 | AC-08 | given the digest-pinned images, when `docker compose up --build -d` runs, then every service is healthy on WSL (and on the Mac, or reported as not verified) | local run |
| TC-18 | AC-09 | given the playmatch application role, when it reads its own tables, then it succeeds; when it reads `auth.app_user`, then PostgreSQL refuses | IT |
| TC-19 | AC-09 | given the application role, when it tries `CREATE TABLE` in its own schema, then it is refused (only the migration role may) | IT |
| TC-20 | AC-10 | given a mounted secret file, when a service starts, then it connects with the password from the file; given no file, then the environment variable is used | IT |
| TC-21 | AC-10 | given a clean machine, when the §0 first-run commands are executed, then the stack is healthy with no extra step | local run |
| TC-22 | regression | given the whole suite, when `scripts/precommit.sh` runs, then `PIPELINE OK`, and the end-to-end smoke test passes | pipeline |

## 10. Open decisions and assumptions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Which L-31 items stay in this feature and which move to Staging deployment (L-32)? | (a) as in this design: the proxy items (HSTS enforcement, proxy rate limit, production Compose, backups and restore test) move to L-32, everything else stays here · (b) everything in this feature, which blocks it until a server exists | **(a)** — nothing here needs a server, so the feature can be finished and verified locally, and L-32 inherits a written requirement list |
| D-2 | Shape of the global failed-login budget (the L-26 trade-off: a global limit can be used to lock everyone out) | (a) when the budget is spent, only addresses that have **not** had a successful login in the last 24 h get `429`; known-good addresses keep working · (b) a plain global `429` for everyone until the window ends · (c) no global budget, per-address only | **(a)** — it stops spraying from new addresses while a real user who signed in from that address recently is not locked out. Cost: one more small in-memory map holding truncated addresses only |
| D-3 | The rate-limit numbers in §5.3 | (a) as proposed (10 / 10 / 120 / 300 per minute, global 100 failures per 5 min) · (b) other numbers | **(a)** as a starting point: they are configuration values, and staging is where they get tuned. The polling player page (one request every few seconds) stays far below 300 per minute |
| D-4 | Audit trail as log lines or a database table | (a) log lines only for now · (b) an `audit_event` table per service | **(a)** — no new table and no new retention duty under the personal-data law, and the log answers "who did what" in a pilot. A table can follow when there is a reason to query it |
| D-5 | One or two database roles per service | (a) two (application + migration), as OD-39 says · (b) one per service | **(a)** — the application role then cannot change the schema at all, which is most of the value; the cost is four more passwords in `.env` |
| D-6 | Do the integration tests run under the per-service roles? | (a) yes: create the roles in `faircourt_test` too and let each service's tests use its own role, so the grants are really tested (TC-18 and TC-19 need this) · (b) no: tests keep the shared user and the grants are checked by hand once | **(a)** — otherwise the main benefit is never checked by CI. It needs the roles in the test database and a small change to the test datasource configuration |
| D-7 | New copy for a `429` outside the login screen | (a) one new line, "Too many requests. Wait a moment and try again." · (b) reuse the existing "Too many attempts. Try again later." everywhere | **(a)** — "attempts" reads oddly when a player only refreshed too often; one short new string |

Assumptions, to be corrected at Gate 1 if wrong:

- The pilot runs **one** gateway instance, so in-memory counters are acceptable. With more instances the limits become
  per instance; that is a written limit, not a hidden one.
- No reverse proxy exists yet, so the trusted-proxy list is empty locally and filled in L-32.
- Pinning the base images by digest changes no version: same tag, same content.

## 11. Out of scope

- Reverse proxy, TLS, HSTS actually being enforced, the proxy-level per-address limit, serving the built frontend, the
  production Compose file that publishes only 80 and 443, encrypted off-site backups and the restore test → Staging
  deployment (L-32), using the requirements written here.
- A CSP violation report collector → not planned (it would be a new service).
- Public signup and its abuse controls, CAPTCHA, device limits → L-33, L-11.
- Phone OTP and SMS-pumping defences → L-38.
- Legal documents, consent records, breach process → L-35.
- Penetration test, web application firewall, intrusion detection → not planned; the owner decides after the pilot.
- Changing any pinned framework or library version → needs its own owner approval.
