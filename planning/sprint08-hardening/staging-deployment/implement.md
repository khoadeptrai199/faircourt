# F28 implementation — Staging deployment

Design: [design.md](design.md) — `APPROVED` 2026-12-11 (Gate 1, every recommendation in §10).

Status of this file: Gate 2 approved 2026-12-11. T01–T07 done locally on 2026-12-11 (WSL); T08 onwards wait for the owner (server, domain).

## Tasks

Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`. **Owner** = a step only the owner can do (paying, DNS, GitHub
settings, commands on the server). Claude prepares the exact commands in `RUNBOOK.md`, never receives a server
password, private key or application secret, and checks the outputs the owner pastes. Tasks T01–T07 need nothing from
the owner and are done first, in one go; the build loop then stops at T08 and waits for the owner.

| Task | Covers | Description | Files | Who | Status |
|---|---|---|---|---|---|
| T01 | AC-13 | Fetch `main` (branch already based on `5d19562`); baseline `scripts/precommit.sh` before any change | — | Claude | `DONE` |
| T02 | AC-11, D-1 | Measure the stack on WSL under the proposed limits (512 MiB per Java service with `-XX:MaxRAMPercentage=60`, 512 MiB Postgres) using a throwaway override file in the scratchpad (not committed) while running the §0 demo through the gateway; record peaks per container; set final limits = peak + 30 %; confirm that 4 GB leaves ≥ 0.5 GB for the OS (D-1) or report that it does not | — | Claude | `DONE` |
| T03 | AC-07 | `staging` profile (D-5): the three seeders accept `local` **or** `staging`; new `application-staging.yaml` in auth-service with `faircourt.seed.host-email: "${DEMO_HOST_EMAIL:host@faircourt.local}"` and `faircourt.seed.password: "${DEMO_PASSWORD}"` (no default); tests TC-14, TC-15 | 3 × `LocalDemoSeeder.java`, `auth-service/src/main/resources/application-staging.yaml`, new `StagingSeedProfileIT.java` (auth-service) | Claude | `DONE` |
| T04 | AC-06 | `_FILE` fallback: `postgres/init/02-service-roles.sh` and `scripts/db-roles.sh` read `FC_<SVC>_<APP\|MIGRATE>_PASSWORD_FILE` when the plain variable is empty; local behaviour unchanged; proved in a throwaway Postgres container (TC-16) | the two scripts | Claude | `DONE` |
| T05 | AC-03 | Web image: `deploy/web/Dockerfile` (Node stage = same pinned image as `frontend/Dockerfile`, `npm ci` + `npm run build`; runtime = `caddy:2.11.9-alpine@sha256:003a9780…`), `deploy/web/Dockerfile.dockerignore`, `deploy/web/Caddyfile` (design §5.3). Build on WSL, run against the local stack with a local host name and Caddy's internal certificate; TC-03, TC-04, TC-17 locally | `deploy/web/*` | Claude | `DONE` |
| T06 | AC-02, AC-04, AC-05, AC-06, AC-11 | `deploy/staging/compose.yaml` + `deploy/staging/env.example` (design §5.2): two networks with a fixed `edge` subnet, trusted proxies = that subnet, secrets as files, hardening, limits from T02. `docker compose config` clean; full dry run on WSL as a **separate Compose project** (`-p faircourt-staging-dryrun`, own volumes, no published port clash: the dry run publishes Caddy on loopback high ports through a scratchpad-only override) with throwaway secret files and locally built images; TC-02 (file part), TC-06, TC-11, TC-18, TC-19, TC-20 locally | `deploy/staging/compose.yaml`, `deploy/staging/env.example` | Claude | `DONE` |
| T07 | AC-08, AC-09, AC-10 | `deploy/staging/deploy.sh`, `backup.sh`, `restore-test.sh` (design §5.5, §5.6) checked with `bash -n` and `shellcheck` if present (else reported as not run), exercised against the dry run (TC-08 argument check, TC-09 pruning, TC-10 restore); `deploy/staging/RUNBOOK.md` (design §5.1, first manual deploy, rollback, restore test, rotating a secret, removing the dry-run project) | `deploy/staging/*.sh`, `RUNBOOK.md` | Claude | `DONE` |
| T08 | D-1, D-2 | Buy VinaHost Cheap-SSD4 (after checking Ubuntu 24.04, data-centre city and sign-up requirements on the order page) and the domain; DNS `A` record `staging.<domain>` → server IPv4 | — | **Owner** | `TODO` |
| T09 | AC-10 | Runbook steps 1–9 on the server; paste the check outputs (TC-12) | — | **Owner** (+ Claude checks) | `TODO` |
| T10 | AC-01…AC-07, AC-11 | First manual deploy: the owner runs the image push once from WSL (`docker login ghcr.io` with a personal token the owner creates and deletes afterwards — or, if the owner prefers, T11's workflow with the deploy job disabled), sets the packages public (D-4), `docker compose up -d` on the server with the Let's Encrypt **staging** CA; then removes `acme_ca` and redeploys for the real certificate | — | **Owner** + Claude | `TODO` |
| T11 | AC-08 | `.github/workflows/deploy-staging.yml` (design §5.4); owner creates environment `staging` with `STAGING_SSH_KEY`, `STAGING_KNOWN_HOSTS`, `STAGING_HOST`; first automatic deploy after a merge; one rollback by dispatch (TC-08) | `.github/workflows/deploy-staging.yml` | Claude + **Owner** | `TODO` |
| T12 | AC-09 | Nightly backup timer on the server; restore test on the server (TC-09, TC-10) | — | **Owner** + Claude | `TODO` |
| T13 | AC-03 | Owner's browser pass over every page with CSP report-only; no violation → switch to enforced in the Caddyfile → deploy → re-check (TC-03) | `deploy/web/Caddyfile` | **Owner** + Claude | `TODO` |
| T14 | AC-01, AC-02, AC-04, AC-05, AC-12 | Checks from outside the server (TC-01, TC-02, TC-04, TC-05) and `/acceptance-check` against staging (TC-13) | — | Claude (+ owner's browser) | `TODO` |
| T15 | — | `.github/dependabot.yml` docker entry for `/deploy/web`; docs: ROADMAP L-01 / L-32 rows, `CLAUDE.md`, sprint gate evidence | listed files | Claude | `TODO` |
| T16 | — | Reviews (`scope-guardian`, `privacy-reviewer`) on the diff, fixes, `scripts/precommit.sh`, status `IN_REVIEW` | `review.md` | Claude | `TODO` |

Order and stop points: T01–T07 run without stopping (local only, nothing leaves the machine). Then Claude reports and
waits for T08/T09. Every outward step (first push to GHCR, first deploy, enabling the workflow) is announced in the
conversation before it runs, even though Gate 2 covers it.

## Test cases

Oracle = where the expected value comes from. "Design" = design.md of this feature; "SB" = Security baseline design.

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | HTTP, owner's machine | staging deployed with the production CA | `curl -sI https://staging.<domain>/` and `curl -sI http://staging.<domain>/` | first: `200`; certificate issuer (`curl -v` / `openssl s_client`) is Let's Encrypt, not the staging CA; second: `308` (or `301`) with `Location: https://…` | Design §5.3; Caddy automatic HTTPS |
| TC-02 | AC-02 | network + file | staging running | from the owner's machine try TCP 22, 80, 443, 5432, 8080, 9090–9094 (`nc -zvw3` or PowerShell `Test-NetConnection`); `grep -n 'ports:' deploy/staging/compose.yaml` | 22/80/443 open, all others closed or filtered; `ports:` appears only under the `web` service | Design §5.2, research A2 |
| TC-03 | AC-03 | HTTP + browser | staging running | `curl -sI` on `/`, on `/g/<public code>` (deep link) and on `/api/v1/auth/csrf`; browser pass over home, public game, login, host board, review, my game, find a game (list + map) | `/` and deep link: `200` HTML of the app (not 404), `Strict-Transport-Security: max-age=31536000; includeSubDomains`, `X-Robots-Tag: noindex, nofollow`, `Content-Security-Policy-Report-Only` with exactly the SB §5.2 text (later `Content-Security-Policy`), nosniff, `Referrer-Policy: no-referrer`; API: the SB §5.1 headers, `Cache-Control: no-store`, exactly one `Strict-Transport-Security`; browser console: no CSP report, map tiles load | Design §5.3, D-11; SB §5.1, §5.2 |
| TC-04 | AC-04 | browser + `curl` | staging running | log in as the demo host; check in as a guest on the demo game in a private window; send `POST /api/v1/auth/logout` without the `X-CSRF-TOKEN` header | `Set-Cookie: __Host-fc_sid=…; Path=/; Secure; HttpOnly; SameSite=Lax`, `__Host-fc_guest=…` with the same flags; the request without CSRF gets `403` | §0, §12; CLAUDE.md login decision |
| TC-05 | AC-05 | `curl` loop, owner's machine | staging running, fresh minute | 11 `POST /api/v1/auth/login` (wrong password, CSRF bootstrapped) from one address; repeat in the next window with a different random `X-Forwarded-For: 203.0.113.<n>` on every request | 11th answer `429` with `Retry-After` and `{"code":"TOO_MANY_REQUESTS"…}` in both runs (the forged header does not create new keys) | SB §5.3, §5.4; Caddy reverse_proxy docs |
| TC-06 | AC-06 | server / dry run | stack running | `docker inspect --format '{{json .Config.Env}}'` per container; `docker history --no-trunc` per image; `git grep` for each staging secret value (owner runs it with the value from the password manager, output only the count) | no password, token or secret in any env list or image layer; `git grep` count 0 | Design §5.2, §8; research A6 |
| TC-07 | AC-06 | dry run | gateway and playmatch-service started with `INTERNAL_TOKEN_SECRET` only as a file in `/run/secrets/` and no such environment variable | open a host route through Caddy as the demo host | answers `200` (the identity token is signed and checked with the file value); with the file removed the service does not start | SB §5.7; Spring configtree (not verified before → this test) |
| TC-08 | AC-08 | server + GitHub Actions | workflow and environment set up | (a) merge a docs-only change to `main`; (b) dispatch the workflow with the previous SHA; (c) on the server run `ssh -i <ci key> deploy@host 'abc; rm -rf /'` and `… ' '` | (a) CI green → "Deploy staging" green → `docker compose ps` image tags = new SHA, `deployed.log` has a line with it; (b) tags = previous SHA, smoke check green; (c) refused with a message, exit ≠ 0, nothing changed (`deployed.log` unchanged) | Design §5.4, §5.5 |
| TC-09 | AC-09 | server / dry run | 16 nightly and 12 pre-deploy dumps present (dry run: created with `touch -d`) | run `backup.sh nightly` | a new dump exists, mode `0600`; afterwards exactly 14 nightly and 10 pre-deploy dumps remain, the oldest ones removed, no other file touched | Design §5.6 |
| TC-10 | AC-09 | server / dry run | a dump taken a moment ago, no writes since | `restore-test.sh <dump>` | prints one line per table of `auth`, `player`, `playmatch`, `rating` with equal live and restored counts; exit 0; the throwaway container and its volume are gone afterwards, the live volume untouched (`docker volume ls` before/after) | Design §5.6 |
| TC-11 | AC-11 | dry run + server | stack running under limits | `docker inspect` (User, ReadonlyRootfs, CapDrop, CapAdd, SecurityOpt, Memory) per container; `docker stats` during the §0 demo; `docker events --filter event=oom` | Java services: `User 10001:10001`, read-only root, `CapDrop [ALL]`, `no-new-privileges`, memory limit as set in T02; Caddy: `CapAdd [NET_BIND_SERVICE]`; no OOM event; total used on the 4 GB server leaves ≥ 0.5 GB available (`free -m`) | Design §5.2, T02 |
| TC-12 | AC-10 | server | runbook applied | `sudo sshd -T \| grep -E 'permitrootlogin\|passwordauthentication'`; `sudo ufw status verbose`; `cat /etc/apt/apt.conf.d/50unattended-upgrades \| grep -E 'Automatic-Reboot'`; `cat /etc/docker/daemon.json`; `ssh -i <ci key> deploy@host` with no command | `permitrootlogin no`, `passwordauthentication no`; ufw allows 22, 80, 443 only; `Automatic-Reboot "true"` and time `04:00`; `json-file` with `max-size 10m`, `max-file 5`; the CI key gets the deploy script's refusal, no shell | Design §5.1 |
| TC-13 | AC-12 | browser + HTTP | staging with fresh demo data | `/acceptance-check` with the staging URL and the staging demo password (owner types it; it is not written into any file) | the six §0 steps `PASS`, or each failure listed with evidence | §0 |
| TC-14 | AC-07 | IT (auth-service) | profile `staging`, `DEMO_PASSWORD` set to a test value | context starts | the demo host can be verified with that value and not with `FairCourtDemo!1`; 1 host + 8 players exist | Design D-5 |
| TC-15 | AC-07 | IT (auth-service) | profile `staging`, no `DEMO_PASSWORD` | context starts | start fails with an unresolved-placeholder error for the demo password; no row written | Design D-5 |
| TC-16 | AC-06 | shell, throwaway container | a new Postgres container with `FC_<…>_PASSWORD_FILE` pointing at mounted files and the plain variables unset; and a second run with only the plain variables | init script runs | both runs create the eight roles; `psql` login with each file value works; with neither set the script stops with a clear message (same as today) | Design §4 |
| TC-17 | AC-03 | local, web image | web image built | `docker run` the image against the local gateway; open `/`, a deep link, `/assets/<hashed>.js`, `/api/v1/public/games/<code>` | app loads; deep link returns the app; hashed asset has a long cache header, `index.html` does not; API answer comes from the gateway (has `X-Request-Id`) | Design §5.3 |
| TC-18 | AC-05 | dry run | staging Compose dry run | `curl` through Caddy with `X-Forwarded-For: 1.2.3.4` 11 times on login; then directly on the gateway container from another container on `internal` with the same header | through Caddy: the limit keys on the caller (the forged value ignored, `429` on the 11th as in TC-05); direct from `internal`: the header is ignored because that address is not in the `edge` subnet | SB §5.4; design §5.2 |
| TC-19 | AC-02 | dry run | dry run up | `docker compose -p faircourt-staging-dryrun ps --format '{{.Name}} {{.Ports}}'` | only `web` lists published ports | Design §5.2 |
| TC-20 | AC-13 | local | dry run removed (its own project and volumes only, after asking) | `docker compose up --build -d` with the normal `.env`; `scripts/precommit.sh` | local stack healthy on 9090/9091 exactly as before; `PIPELINE OK` | AC-13; CLAUDE.md pipeline |

## Files

Planned (design §6); updated as tasks finish.

| File | Added / changed | Why | Status |
|---|---|---|---|
| `deploy/staging/compose.yaml`, `env.example`, `RUNBOOK.md`, `deploy.sh`, `backup.sh`, `restore-test.sh` | added | design §5.1, §5.2, §5.5, §5.6 | done (T06, T07) |
| `deploy/web/Dockerfile`, `Dockerfile.dockerignore`, `Caddyfile` | added | design §5.3 | done (T05) |
| `.github/workflows/deploy-staging.yml` | added | design §5.4 | T11 |
| `.github/dependabot.yml` | changed | watch `deploy/web` images | T15 |
| `postgres/init/02-service-roles.sh`, `scripts/db-roles.sh` | changed | `_FILE` fallback | done (T04) |
| `auth-service`, `player-service`, `playmatch-service` `LocalDemoSeeder.java` | changed | accept profile `staging` (D-5) | done (T03) |
| `auth-service/src/main/resources/application-staging.yaml`, `StagingSeedProfileIT.java` | added | D-5, TC-14, TC-15 | done (T03) |

Deleted files: none (deletions need explicit owner consent). Pruning of old backup dumps on the server is approved with
the design (§5.6). Removing the local dry-run project and its volumes (T06/TC-20) is asked for at that moment, and
never touches the normal `faircourt` project or its `pgdata` volume.

## Implementation notes (decided while building; pure detail unless marked "owner")

| # | Topic | What was built | Why |
|---|---|---|---|
| N-1 | Memory limits (T02, D-1) — **owner confirmed 512 MiB on 2026-12-11** ("giữ 512 MiB") | Kept the starting values: 512 MiB per Java service (`-XX:MaxRAMPercentage=60`), 512 MiB Postgres, 128 MiB Caddy. Measured peaks through two §0 flows under these limits: gateway 236.6, auth 240.1, player 228.0, playmatch 255.8, rating 251.8, Postgres 113.4, Caddy 14.8 MiB; no OOM event | The plan said "final limit = peak + 30 %". Every limit is already above peak + 30 % (largest: playmatch 255.8 × 1.3 = 333 MiB). Lowering a Java limit also lowers its heap (60 % of the limit), so the measured peak would no longer hold; a new measurement would be needed. With all limits reached at once the stack uses 3.2 GiB, which leaves more than 0.5 GB on the 4 GB server, so D-1 (4 GB) stands. Measured on WSL with 12 CPUs; the server has 4 vCPUs (JVM thread counts differ) → re-measured on the server in TC-11 |
| N-2 | Secret file permissions (design §5.1 step 8 said files `0440`, group of the service user) | Files `0444`, folder `0750 root:deploy` | A bind-mounted secret keeps its permission bits inside the container, and two different users read the same file (the services as `10001`, Postgres's role script as `postgres`). `0444` inside a folder only root and `deploy` can open keeps other server users out; `deploy` is root-equivalent anyway (docker group) |
| N-3 | Certificate authority switch (design §5.3, T10) | `acme_ca {$ACME_CA:https://acme-v02.api.letsencrypt.org/directory}` in the Caddyfile; `ACME_CA` set in the server `.env` for the first runs only | The design commented the line in and out, which needs two image builds; an environment value only needs the web container recreated. Checked on the dry run: with the default value, `localhost` still gets Caddy's internal certificate |
| N-4 | Dry-run switches | `IMAGE_REGISTRY` and `SECRETS_DIR` in the Compose file (defaults = the server values); `FAIRCOURT_DIR`, `BACKUP_DIR`, `SMOKE_PORT`, `SMOKE_INSECURE` in the scripts (defaults = the server values) | So the very same files run on the dry run without edits |
| N-5 | Pull policy | `docker compose pull --quiet --policy missing` in `deploy.sh` | A tag is one commit and never changes; a rollback to an image already on the server needs no download |
| N-6 | `Cache-Control` (design §5.3 left the exact lines to implementation) | `/assets/*`: `public, max-age=31536000, immutable`; everything else: `no-cache` | Hashed file names change on every build; `index.html` must be checked on every load so a deploy is seen at once |
| N-7 | Postgres init on staging | Only `02-service-roles.sh` is mounted (as a single file, mode `755` like in git) | `01-create-test-db.sql` is local only; the role script skips the missing `faircourt_test` database |
| N-8 | Caddy health check | `wget` on Caddy's admin endpoint `http://127.0.0.1:2019/config/` inside the container | Port 80 redirects to HTTPS and the certificate does not match `127.0.0.1`; the admin endpoint listens only inside the container |
| N-9 | TC-15 split | In the test: the staging file leaves `faircourt.seed.password` unresolvable without `DEMO_PASSWORD`, and the seeder takes it without a default; the real start refusal is checked on the dry run | The test container has `DEMO_PASSWORD` in its environment (end-to-end smoke test), so a full start inside the test would find it |
| N-10 | TC-12 oracle | `apt-config dump \| grep Automatic-Reboot` instead of reading `50unattended-upgrades` | The runbook writes the setting into its own file `52faircourt-reboot`, so the merged configuration is the right thing to read |
| N-11 | Found, not fixed (outside this feature) | Answers of routes the gateway forwards to a service (e.g. `GET /api/v1/public/games/{code}`) carry `X-Request-Id` twice (same value); gateway-own routes carry it once. Seen directly on the gateway (`localhost:9090`) too, so it is not caused by Caddy | Harmless (same value), but untidy; proposed as a small later fix |

## Commands executed

Only commands that were actually run, with their real result. Machine: Windows PC, WSL Ubuntu 24.04 `x86_64`, Docker
Engine 29.5.3, Compose v5.1.4. Helper scripts used for the dry run lived in the session scratchpad, not in the repo.

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-11 | Windows / WSL | `docker stats --no-stream` on the running local stack (idle, no memory limits) | gateway 344.6 MiB, auth-service 372 MiB, player-service 365.3 MiB, playmatch-service 487.5 MiB, rating-service 377.6 MiB, postgres 145 MiB, frontend (dev server) 211.7 MiB, mailpit 23.8 MiB |
| 2026-12-11 | Windows / WSL | `docker buildx imagetools inspect caddy:2.11.9-alpine` | index digest `sha256:003a97808e781aa9f7e75cc2f43d34d461099031faf5e20faefb9f61126836f0`; platforms include linux/amd64 and linux/arm64/v8 |
| 2026-12-11 | Windows | GitHub API: repository `khoadeptrai199/faircourt`; latest release of `caddyserver/caddy` | `visibility: public`; Caddy `v2.11.9`, published 2026-11-05 |
| 2026-12-11 | Windows / WSL | T01: `git fetch origin main`; `git rev-parse HEAD origin/main` | both `5d19562…` (branch contains main) |
| 2026-12-11 | Windows / WSL | T01: `scripts/precommit.sh` (baseline; the role-script edit of T04 was written while it ran — shell scripts are not part of the pipeline) | `PIPELINE OK`, `BUILD SUCCESS` |
| 2026-12-11 | Windows / WSL | T03: `docker compose run --rm --build backend-format`; `docker compose --profile test run --rm --build backend-test mvn -B -pl services/auth-service -am verify -Dit.test=StagingSeedProfileIT …` | first two runs FAIL (first: the TC-15 check started a context without a strict placeholder resolver; second: run without `--build`, old test code in the image); after rewriting TC-15 (N-9): `Tests run: 3, Failures: 0`, `BUILD SUCCESS` |
| 2026-12-11 | Windows / WSL | T04: `bash -n` on both role scripts | OK |
| 2026-12-11 | Windows / WSL | T04 / TC-16: three throwaway Postgres containers on a throwaway network (only `*_FILE` with files ending in a newline / only plain variables / neither), logins from a second container | file values: 8/8 logins, wrong password refused; plain values: 8/8; neither: `… (or their *_FILE variants) must be set`, exit 1. Containers, their volumes and the network removed. (A first attempt logged in over `127.0.0.1` inside the container, which the image trusts without a password — discarded) |
| 2026-12-11 | Windows / WSL | T05: `docker build -f deploy/web/Dockerfile .`; run against the local stack (`--network faircourt_default`, `STAGING_HOST=localhost`, loopback 9095/9096), `curl` only | `/`, `/g/<code>`, `/assets/<hash>.js`: 200 with HSTS, `X-Robots-Tag`, CSP report-only (SB §5.2 text), nosniff, `Referrer-Policy`, COOP, `Permissions-Policy`; assets `public, max-age=31536000, immutable`, pages `no-cache`; `/api/v1/auth/csrf` and public game: gateway headers + `Cache-Control: no-store`, exactly one HSTS; `/actuator/health` answers the app's HTML (not forwarded); `http://` → `308` to `https://`. Test container removed |
| 2026-12-11 | Windows / WSL | T06: built 5 service images (`backend/Dockerfile`, target `runtime`) and the web image as `local/faircourt-*:dryrun`; `docker compose -p faircourt-staging-dryrun -f compose.yaml config -q`; `up -d --wait` with a scratchpad override (Caddy on 127.0.0.1:9095/9096) and 11 throwaway secret files | config OK; all 7 containers healthy as user `10001`, read-only, no capabilities |
| 2026-12-11 | Windows / WSL | T02 / TC-04 / TC-07: §0 flow through Caddy twice (Python, https): host login, create game, 8 members join, guest check-in, approve, 2 × suggestions → confirm → start → finish, logout without CSRF; `docker stats` sampled (231 samples); `docker events --filter event=oom` | every step expected status; logout without CSRF `403`; cookies `__Host-fc_sid` and `__Host-fc_guest` with `HttpOnly; Path=/; SameSite=Lax; Secure`; host routes `200` with `INTERNAL_TOKEN_SECRET` only as a file; demo password read from a file ending in a newline works; peaks in N-1; no OOM |
| 2026-12-11 | Windows / WSL | TC-06: secret values searched in `docker inspect .Config.Env` of every container and `docker history --no-trunc` of every image | 0 found; only `*_PASSWORD_FILE` names on Postgres |
| 2026-12-11 | Windows / WSL | TC-11 / TC-19: `docker inspect` per container; `docker compose ps` publishers | Java services `user=10001:10001 ro=true capdrop=[ALL] no-new-privileges mem=536870912`; Caddy `capdrop=[ALL] capadd=[CAP_NET_BIND_SERVICE]`, 128 MiB; Postgres `no-new-privileges`, 512 MiB; only `web` has host ports; services and Postgres on `internal` only, gateway on `edge` + `internal` |
| 2026-12-11 | Windows / WSL | TC-18: 11 failed logins (distinct emails) through Caddy, each with a different forged `X-Forwarded-For`; then 11 straight to the gateway from a container on `internal`, same idea | both `401` × 10 then `429`; forged addresses never appear in the gateway log. (A first run with one email hit the per-email throttle at the 6th attempt — discarded) |
| 2026-12-11 | Windows / WSL | TC-15 (runtime) / TC-07 (b): auth-service without the `DEMO_PASSWORD` file and gateway without the `INTERNAL_TOKEN_SECRET` file (scratchpad override), then restored | both restart-loop with `Could not resolve placeholder 'DEMO_PASSWORD'` / `'INTERNAL_TOKEN_SECRET'`; after restore all healthy |
| 2026-12-11 | Windows / WSL | T07: `bash -n` on the three scripts; `shellcheck` | `bash -n` OK; **shellcheck not installed → not run** |
| 2026-12-11 | Windows / WSL | TC-08 on the dry run: `deploy.sh` with `abc; rm -rf /`, a blank, `<sha>; id`, an upper-case 48-character string, no command; then deploys of local tags A, B, A (by argument) | the five refused with exit 2, no dump, `deployed.log` empty; A, B, A deployed (exit 0, dump first, all containers on the requested tag, smoke check green), `deployed.log` has three lines |
| 2026-12-11 | Windows / WSL | TC-09 on the dry run (backup folder on the Linux file system): 16 nightly + 12 pre-deploy fake dumps, a manual dump and a text file; `backup.sh nightly`; bad arguments | new dump mode `600`, 47 446 bytes; 14 nightly and 10 pre-deploy left, the 3 + 2 oldest removed; manual dump and text file kept; `weekly` and `pre-deploy nope` refused (exit 2) |
| 2026-12-11 | Windows / WSL | TC-10 on the dry run: `restore-test.sh <new dump>`; `docker volume ls` before/after | 15 tables in `auth`, `player`, `playmatch`, `rating`, equal counts, `OK`, exit 0; no container or volume left; `faircourt_pgdata` and the dry run's `pgdata` still present |
| 2026-12-11 | Windows / WSL | Caddyfile with `acme_ca {$ACME_CA:…}` (N-3): web image rebuilt, web container recreated on the dry run | healthy; `ACME_CA` = production URL; `/` 200; certificate issuer `Caddy Local Authority - ECC Intermediate` |
| 2026-12-11 | Windows / WSL | TC-20: `docker compose config -q` (local); `git diff --quiet` on `compose.yaml`, `frontend/Dockerfile`, `backend/Dockerfile`, `.env.example`; `scripts/precommit.sh` (dry run stopped, not removed) | dry run stopped (exit 0); `LOCAL_CONFIG_OK`, `LOCAL_FILES_UNCHANGED`; `PIPELINE OK`, `BUILD SUCCESS`, 0 failures (auth-service ITs incl. `StagingSeedProfileIT`), 4 min 28 s |
| 2026-12-11 | Windows / WSL | Dry-run removal (owner consent "đồng ý xoá dry run"): listed the project's containers, networks, volumes and the `local/faircourt-*` images first; then `docker rm` / `docker network rm` / `docker volume rm` by exact `faircourt-staging-dryrun*` name and `docker rmi` of the 18 `local/faircourt-*` tags | 7 containers, 2 networks, 3 volumes, 18 image tags removed; afterwards 0 left of each; `faircourt_pgdata` present; normal `faircourt` stack untouched (all healthy) |
| 2026-12-11 | Windows / WSL | TC-20 (rest): `docker compose up --build -d --wait` with the normal `.env`; `curl` frontend `/` (9091) and gateway `/api/v1/auth/csrf` (9090); demo host login through 9091 and `GET /api/v1/host/games` | up in 38 s, all 8 services healthy; `/` 200, csrf 200; login 200, host games 200 (local seed still under the `local` profile) |

## Acceptance evidence

Local evidence from the dry run is listed; an AC becomes `PASS` only with its staging-server evidence (T09–T14).

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01 | `NOT VERIFIED` | needs the server and domain; locally only `http → https` `308` and Caddy's internal certificate |
| AC-02 | TC-02, TC-19 | `NOT VERIFIED` | dry run: only `web` publishes ports; outside port scan needs the server |
| AC-03 | TC-03, TC-17 | `NOT VERIFIED` | dry run / T05: all headers as designed, deep link and caching correct; browser pass and enforced CSP need the server |
| AC-04 | TC-04 | `NOT VERIFIED` | dry run: `__Host-` cookies with `Secure; HttpOnly; SameSite=Lax`, write without CSRF `403`; repeat on the server |
| AC-05 | TC-05, TC-18 | `NOT VERIFIED` | dry run: forged `X-Forwarded-For` creates no new key, through Caddy and directly; keying on a real public client address needs the server |
| AC-06 | TC-06, TC-07, TC-16 | `NOT VERIFIED` | dry run: no secret in env or image layers, secrets work only as files, `_FILE` fallback works; server check and `git grep` pending |
| AC-07 | TC-14, TC-15 | `NOT VERIFIED` | IT green (TC-14, TC-15 config part); dry run refuses to start without the file; the browser login on staging pending |
| AC-08 | TC-08 | `NOT VERIFIED` | dry run: refusals, deploy and rollback by script; workflow (T11) pending |
| AC-09 | TC-09, TC-10 | `NOT VERIFIED` | dry run: pruning and restore test; nightly timer on the server pending |
| AC-10 | TC-12 | `NOT VERIFIED` | runbook written; server pending |
| AC-11 | TC-11 | `NOT VERIFIED` | dry run: hardening as designed, no OOM through two §0 flows; server measurement pending |
| AC-12 | TC-13 | `NOT VERIFIED` | server pending |
| AC-13 | TC-20 | `PASS` | local `compose.yaml`, Dockerfiles, `.env.example` unchanged; `docker compose up --build -d` healthy with the existing `.env`, demo login works; `PIPELINE OK` (2026-12-11, WSL). Not run: a fresh first start with a new `.env` and an empty volume; the changed role script's plain-variable path was covered by TC-16 instead |
