# F27 — Security baseline

| Field | Value |
|---|---|
| Sprint | S08 Deployment readiness |
| Status | `DONE` |
| Blueprint | §0 (CSRF stays on, cookie flags, no shortcuts for the demo), §7, §12, §13, §15 |
| Depends on | F03 (account login), F06/F07 (host routes), F17/F24 (CI) |
| Waiting for | — |
| Suggested branch | `feature/security-baseline` |
| Last updated | 2026-12-11 |

Docs: [design.md](design.md) · implement.md · review.md (added when each phase starts)

## Goal

Before anything is put on a server, the application answers with hardened headers, limits how fast anonymous callers can
hit it, records what a host did, checks its own dependencies and actions in CI, and gives each service its own database
user. Nothing a player or a host can see changes, except that abusive request rates are answered with `429`.

This is step 2 of the order the owner approved on 2026-12-10 (ROADMAP §4.1); the backlog item is L-31, and it absorbs
L-26 (password spraying across many emails) and OD-39 (one database user per service).

## Scope

- In: response security headers at the gateway and the Content-Security-Policy text for the web app; rate limiting in
  the gateway (per client address, plus a global failed-login budget) and a limit on concurrent password checks in
  auth-service; a trusted-proxy rule for forwarded client addresses; an audit log line for every host action;
  Dependabot and a dependency scan in CI plus a guard that every action is pinned by commit SHA and every base image by
  digest; support for reading secrets from files; one database role per service with a separate migration role.
- Out: the production Compose file, the reverse proxy itself (HSTS enforcement, the proxy-level rate limit, serving the
  built frontend), TLS certificates, encrypted off-site backups and the restore test → Staging deployment (L-32);
  public signup and its abuse controls → L-33; phone OTP → L-38; penetration testing and a WAF → not planned;
  legal documents → L-35.

## Acceptance criteria (approved 2026-12-10)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Every API answer from the gateway carries the agreed security headers (`X-Content-Type-Options`, `Referrer-Policy`, `Cross-Origin-Opener-Policy`, `Cross-Origin-Resource-Policy`, `Permissions-Policy`, an API Content-Security-Policy with `frame-ancestors 'none'`), and `Strict-Transport-Security` only when HTTPS is switched on | IT on the gateway + `curl -i` |
| AC-02 | The web app is served with the agreed Content-Security-Policy in report-only mode locally, and the app works with no violation that breaks a page | browser check (home, public game, host board, map) |
| AC-03 | More than the configured number of anonymous requests per minute from one address to a limited route is answered `429` with `Retry-After` and the body `{"code":"TOO_MANY_REQUESTS",…}`; requests from another address are unaffected | IT |
| AC-04 | Failed logins spread over many different emails stop being answered after the global budget is spent, and a correct login from an address that already succeeded recently still works (D-2) | IT |
| AC-05 | A forwarded client-address header is used only when the request comes from a configured trusted proxy; with no trusted proxy configured (local default) the socket address is used | unit + IT |
| AC-06 | Every host mutation writes exactly one audit line with action, actor user id, game id, target id, outcome and request id, and no name, email, token or cookie | IT asserting on the captured log |
| AC-07 | CI fails when a workflow uses an action that is not pinned by a 40-character commit SHA, and the dependency-scan job runs on every pull request | CI run on the feature branch |
| AC-08 | Every base image in `backend/Dockerfile`, `frontend/Dockerfile` and `compose.yaml` is pinned by digest, and the stack still starts on both machines | `docker compose up --build -d` on WSL (and on the Mac, or reported as not verified) |
| AC-09 | Each service connects with its own database role; that role can read and write its own schema and is refused on every other schema | per-service IT |
| AC-10 | A service reads its database password from a file when one is mounted, and still from the environment variable when it is not; the §0 first run (`cp .env.example .env` → `docker compose up --build -d`) is unchanged | IT + local run |

## Design notes

See [design.md](design.md). No new API route, no new table, no new runtime dependency is proposed; the new code is one
filter plus one helper in `common-web`, configuration, two SQL scripts and CI files.

## Open decisions

All closed at Gate 1 (2026-12-10, owner approved every recommendation in design.md §10).

| ID | Question | Decision |
|---|---|---|
| D-1 | Scope split with Staging deployment | (a) proxy items (HSTS enforcement, proxy rate limit, production Compose, backups and restore test) move to L-32; everything else stays here |
| D-2 | Shape of the global failed-login budget | (a) when the budget is spent, only addresses without a successful login in the last 24 h get `429` |
| D-3 | Rate-limit numbers | (a) 10 / 10 / 120 / 300 per minute, global 100 failed logins per 5 minutes; all configurable |
| D-4 | Audit trail | (a) log lines only for now, no table |
| D-5 | Database roles | (a) two per service: `fc_<svc>_app` and `fc_<svc>_migrate` (OD-39) |
| D-6 | Tests under the per-service roles | (a) yes: roles also in `faircourt_test`, each service's tests use its own role |
| D-7 | New copy for `429` outside login | (a) new string "Too many requests. Wait a moment and try again." |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-10 | Feature created as step 2 of the approved next-steps order (L-31); design written for Gate 1 | Owner, 2026-12-10 ("làm bước 2") |
| 2026-12-10 | Gate 1 (spec) approved by the owner: design.md as written, including D-1…D-7 as recommended, the new CI action (OSV-Scanner, SHA pinned at implementation), the new `.env` keys, the new copy string, the sprint S08 name and the placement of this feature in it, and the revision of AD-12 to one application role plus one migration role per service | Owner, 2026-12-10 ("duyệt hết như đề xuất") |
| 2026-12-10 | Gate 2 (plan) approved by the owner: tasks T01…T31 and test cases TC-01…TC-22 in implement.md as written; implementation started on branch `feature/security-baseline` | Owner, 2026-12-10 ("duyệt gate 2, bắt đầu implement") |
| 2026-12-10 | Build loop finished: all tasks done, scope and privacy reviews run, their findings fixed or recorded; feature set to `IN_REVIEW` for Gate 3 | Claude, 2026-12-10 |
| 2026-12-11 | Gate 3 (result): the owner merged PR #36 (merge commit `5d19562` on `main`; CI backend, frontend and guards green on `5261dd1` and on the merge) and asked to mark the feature done. Status DONE. The pre-deployment items in review.md §3 are carried into Staging deployment (F28) | Owner, 2026-12-11 ("đánh dấu F27 DONE") |
