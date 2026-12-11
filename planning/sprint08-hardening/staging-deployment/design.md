# F28 design — Staging deployment

Status: `APPROVED` (2026-12-11, by owner: every recommendation in §10)

## 1. Summary

FairCourt runs today only on the owner's two machines. This feature puts it on one small server in Vietnam (OD-32) as a
**staging** environment: reachable over HTTPS, filled with fake demo data only, updated automatically from `main`.
It is the first deployment, so it is also where the pre-deployment gate items collected since the Account login
feature are finally applied (L-01, Security baseline review §3).

The owner learns by doing (L-32): every step is done once by hand from a written runbook before it is automated, and
each automated step is a plain shell command that can be read and re-run.

### What changes, in one view

| Area | Now (local) | On staging |
|---|---|---|
| Entry point | Vite dev server on `localhost:9091` proxies `/api` to the gateway | **Caddy** on 80/443: serves the built web app, forwards `/api/*` to the gateway; same origin, so CORS stays closed |
| HTTPS | none (`COOKIE_SECURE=false`) | automatic certificate from Let's Encrypt (Caddy), `COOKIE_SECURE=true`, `__Host-` cookie names, HSTS |
| Published ports | 9090–9094 on loopback | **only Caddy** publishes 80 and 443; Postgres, JDWP and Mailpit are not deployed or not published |
| Images | built on the machine from source | built once in GitHub Actions, pushed to GHCR, tagged with the commit SHA, pulled by the server |
| Secrets | `.env` with public development values | fresh random values in files under `/run/secrets/` (Security baseline §5.7), never in git, image or environment |
| Client address | socket address (no proxy) | gateway trusts `X-Forwarded-For` only from the Compose network that holds Caddy (`faircourt.security.trusted-proxies`) |
| Data | demo seed with the public demo password | demo seed with a random demo password (D-5); fake data only, never a real person |
| Mail | Mailpit catches everything | no mail leaves staging (D-9) |
| Backups | none | `pg_dump` before every deploy and nightly, pruned, with a tested restore |
| Deploy | — | merge to `main` → CI green → images pushed → SSH runs one deploy script on the server (D-3) |

Reused: the Security baseline headers, rate limits, trusted-proxy rule, configtree secrets and per-service database
roles; the CI workflow's pinned actions and its Docker layer cache; the existing Dockerfiles. New: deployment files
under `deploy/`, one workflow, one image (Caddy + built web app).

## 2. References

- Blueprint §0: "Configure `COOKIE_SECURE=false` for local plain HTTP and `true` when served over HTTPS." "Keep player
  data private and host mutations host-only, even if a shortcut would make the demo easier." The six acceptance steps
  of §0 are the staging smoke test (AC-12).
- Blueprint §7 (privacy: store only necessary personal data), §12 (guest cookie HttpOnly, SameSite=Lax), §15 (no open
  CORS), §17 (CI runs backend tests and the frontend build).
- Owner decisions: OD-32 (server in Vietnam), OD-39 / AD-12 revised (two database roles per service), L-01 pre-deployment
  gate (HTTPS, `COOKIE_SECURE=true`, `__Host-` cookies, random `INTERNAL_TOKEN_SECRET`, real SMTP, demo seed off and
  demo password changed), Game map pre-deployment gate (tile provider), Security baseline D-1 (proxy items moved here).
- Security baseline design §5.1 (headers), §5.2 (the web app's CSP text, corrected during implementation), §5.4
  (trusted proxies), §5.7 (secrets from files), §5.8 (roles); its review §3 (items still open before a deployment).
- Local research report "Bảo mật và triển khai FairCourt" (2026-12-10, `docs/reports/`, not in git), sections "Một VPS,
  Caddy, GHCR và SSH" and action list A1–A8. Research, not legal advice; its UNVERIFIED items stay unverified here.
- Caddy documentation, read 2026-12-11:
  - reverse_proxy: "For these X-Forwarded-* headers, by default, the proxy will ignore their values from incoming
    requests, to prevent spoofing", and it "sets or augments the X-Forwarded-For header field"
    (caddyserver.com/docs/caddyfile/directives/reverse_proxy). Whether it *replaces* or *appends* when no
    `trusted_proxies` is set is not stated in those words → checked by AC-05.
  - header: "With no prefix, the field is set (overwritten)"; `defer` is "necessary to ensure the header is set after
    the proxy writes its headers" (…/directives/header).
  - global options: `acme_ca https://acme-staging-v02.api.letsencrypt.org/directory` — "strongly recommended … for
    testing or development"; `email` is "Mainly used when creating an ACME account with your CA" (…/caddyfile/options).
  - modules page, about non-standard modules such as a rate limiter: "This module does not come with Caddy"; they are
    added with `xcaddy build --with` (caddyserver.com/docs/modules/). The rate-limit module's own page was not read.
  - try_files: the page shows `try_files {path} /index.php`; the single-page-app form `try_files {path} /index.html`
    is derived from it, **not quoted**, and is checked by TC (deep link reload).
- Caddy release `v2.11.9`, published 2026-11-05 (GitHub releases API, read 2026-12-11). Image
  `caddy:2.11.9-alpine`, index digest `sha256:003a97808e781aa9f7e75cc2f43d34d461099031faf5e20faefb9f61126836f0`,
  platforms include `linux/amd64` and `linux/arm64/v8` (`docker buildx imagetools inspect`, WSL, 2026-12-11).
- Repository visibility: `public` (GitHub API, read 2026-12-11). This matters for D-4 and for GitHub environments
  (the research report: environments with protection rules on a private repository need a paid plan).

## 3. API contract

No new route, no changed route, no new response field. Caddy forwards only `/api/*` to the gateway; everything else is
the static web app. `/actuator/**` is not forwarded, so health endpoints are not public on staging.

## 4. Data and transactions

- No migration, no new table. Flyway runs at service start exactly as locally, with each service's migration role.
- Database: one Postgres container with a named volume on the VPS; not published to the host network at all. Admin
  access is `docker compose exec postgres psql …` over SSH. (A DBeaver connection would need an SSH tunnel plus a
  loopback-only port; not proposed.)
- Roles: the per-service roles from the Security baseline. `postgres/init/02-service-roles.sh` and
  `scripts/db-roles.sh` read the passwords from `FC_<SVC>_<APP|MIGRATE>_PASSWORD`; they get a fallback to
  `FC_<…>_PASSWORD_FILE` so the passwords can come from secret files on staging (small change to two existing scripts,
  no migration touched).
- Backups (§5.6). Rollback restores code, not data: an older image must still run on the newer schema, so every
  migration keeps being written "expand first, contract later" (research report; recorded as a rule in §5.7).

## 5. Technical design

### 5.1 The server (runbook, owner-operated)

`deploy/staging/RUNBOOK.md` lists every command, in order, for the owner to run once (Claude writes the file; the owner
runs it on the server, Claude checks the pasted output):

1. VPS: Ubuntu 24.04 LTS, `x86_64`, KVM virtualisation (container-based VPS types can break Docker), a public IPv4,
   located in Vietnam (D-1).
2. A named sudo user; SSH by key only, `PermitRootLogin no`, `PasswordAuthentication no`.
3. Firewall `ufw`: allow 22, 80, 443. Because Docker's published ports bypass `ufw` (Docker docs, quoted in the
   research report), the real protection is that **only Caddy publishes ports** (AC-02).
4. `unattended-upgrades` on (Ubuntu default) plus `Automatic-Reboot "true"` at 04:00 Vietnam time; every container has
   `restart: unless-stopped`.
5. Docker Engine and the Compose plugin from Docker's own apt repository; the installed versions are recorded in
   `implement.md` (WSL runs Docker Engine 29.5.3 / Compose v5.1.4).
6. Docker daemon log rotation (`json-file`, `max-size` 10 MB, `max-file` 5 per container). This also sets the
   retention of the audit log lines (Security baseline §5.5 left retention to this feature): they stay until rotated
   out, no separate store.
7. A `deploy` user that is in the `docker` group (note: equivalent to root on that machine) and whose
   `authorized_keys` entry for the CI key is restricted with `command="/opt/faircourt/deploy.sh",restrict`, so the key
   can run the deploy script and nothing else.
8. Directory layout: `/opt/faircourt/` (Compose file, Caddyfile not needed — it is inside the web image —, `.env` with
   non-secret values, scripts), `/opt/faircourt/secrets/` (owner root, group of the service user, `0750`; files `0440`),
   `/var/backups/faircourt/`.
9. Secrets generated on the server (`openssl rand -base64 48` per value), one file each, and a copy kept by the owner
   in a password manager. They never pass through GitHub.

### 5.2 Staging Compose file (`deploy/staging/compose.yaml`)

A separate file, not an overlay of the local `compose.yaml`: nothing is built on the server, and no local-only setting
(ports 9090–9094, JDWP, Mailpit, test and tool profiles, bind mounts of source) can leak in by accident.

- Images: `ghcr.io/khoadeptrai199/faircourt-<service>:${IMAGE_TAG}` for `gateway`, `auth-service`, `player-service`,
  `playmatch-service`, `rating-service`, `web`; Postgres pinned by the same tag and digest as locally.
- Networks: `edge` (Caddy + gateway only, fixed subnet written in the file) and `internal` (gateway, services,
  Postgres). The gateway's `faircourt.security.trusted-proxies` is set to the `edge` subnet, so only Caddy's forwarded
  address is believed. Services and Postgres are not on `edge`.
- Ports: only `web` (Caddy) publishes `80:80`, `443:443` (and `443/udp` for HTTP/3 — **not verified** that the VPS
  firewall needs it; leave it out if it causes trouble, HTTP/1.1 and HTTP/2 are enough).
- Environment (non-secret): `SPRING_PROFILES_ACTIVE` (D-5), `COOKIE_SECURE=true`, `SESSION_COOKIE_NAME=__Host-fc_sid`,
  `GUEST_COOKIE_NAME=__Host-fc_guest`, role user names, service URLs, `MAIL_HOST` (D-9).
- Secrets (Compose file secrets, mounted at `/run/secrets/<name>`, read through the configtree import added by the
  Security baseline): per database service its two role passwords under the property names
  `spring.datasource.password` and `spring.flyway.password`; `INTERNAL_TOKEN_SECRET` for the gateway and
  playmatch-service; the demo password for auth-service (D-5); the Postgres superuser password through the image's
  `POSTGRES_PASSWORD_FILE`. Each container gets only the secrets it uses. That a placeholder such as
  `${INTERNAL_TOKEN_SECRET}` resolves from a configtree file of the same name is **not verified** → TC.
- Hardening per container (research report, OWASP Docker cheat sheet):
  - Java services: `user: "10001:10001"`, `read_only: true`, `tmpfs: /tmp`, `cap_drop: [ALL]`,
    `security_opt: [no-new-privileges:true]`, memory limit, `restart: unless-stopped`.
  - Caddy: `cap_drop: [ALL]`, `cap_add: [NET_BIND_SERVICE]`, `no-new-privileges`, data volume for certificates
    (must survive restarts, or Let's Encrypt limits are hit), memory limit.
  - Postgres: `no-new-privileges`, memory limit; capabilities left at the image default because its entrypoint
    switches user at start (dropping them is **not verified** to work and is not attempted).
- Memory: starting values 512 MiB per Java service with `-XX:MaxRAMPercentage=60`, 512 MiB Postgres, 128 MiB Caddy
  (≈ 3.2 GiB total). Measured locally on WSL 2026-12-11, idle, **without** limits (heap free to grow):
  gateway 345 MiB, auth 372, player 365, playmatch 488, rating 378, Postgres 145 (`docker stats`). Task T02 measures
  again **with** the limits through the §0 demo; the final limit is the measured peak + 30 %. If that does not fit
  4 GB with ≥ 0.5 GB for the OS, the answer to D-1 is 8 GB.

### 5.3 Web image and Caddy (`deploy/web/Dockerfile`, `deploy/web/Caddyfile`)

- Two stages: the same pinned Node image as `frontend/Dockerfile` runs `npm ci` and `npm run build`; the result
  (`dist/`) is copied into `caddy:2.11.9-alpine@sha256:003a9780…` together with the Caddyfile. The local
  `frontend/Dockerfile` (dev server) is not changed.
- Caddyfile, in outline:

```text
{
	# first runs only, then removed (AC-01 needs a publicly trusted certificate):
	# acme_ca https://acme-staging-v02.api.letsencrypt.org/directory
}

{$STAGING_HOST} {
	encode zstd gzip
	header {
		Strict-Transport-Security "max-age=31536000; includeSubDomains"
		X-Robots-Tag "noindex, nofollow"
		defer
	}
	handle /api/* {
		reverse_proxy gateway:8080
	}
	handle {
		root * /srv
		header {
			Content-Security-Policy-Report-Only "<the Security baseline §5.2 text, as corrected>"
			X-Content-Type-Options nosniff
			Referrer-Policy no-referrer
			Cross-Origin-Opener-Policy same-origin
			Permissions-Policy "<the Security baseline §5.1 value>"
		}
		try_files {path} /index.html
		file_server
	}
}
```

- No `email` is set: it is optional for the ACME account (Caddy docs), and leaving it out keeps the owner's address
  out of the CA's records. **Not verified** that Let's Encrypt still issues without it → if refused, the owner decides
  which address to use.
- CSP is report-only first. After the owner has opened home, public game, login, host board, review, my game and the map
  on staging with no violation in the browser console, the header is switched to `Content-Security-Policy` (one line in
  the Caddyfile, a new image, a normal deploy). Both states are evidence for AC-03.
- HSTS is sent by Caddy on every answer (D-11); the gateway's `faircourt.security.hsts` stays `false` so the header is
  not sent twice.
- Hashed files under `/assets/` may be cached by the browser; `index.html` is not (so a deploy is seen at once). Exact
  `Cache-Control` lines are written at implementation and listed in `implement.md`.

### 5.4 Images and registry (CI)

New workflow `.github/workflows/deploy-staging.yml`, using **only actions already pinned in CI** (`actions/checkout`,
`docker/setup-buildx-action`, `crazy-max/ghaction-github-runtime`); login to GHCR with `docker login ghcr.io
--password-stdin` and the job's `GITHUB_TOKEN`; images built with `docker buildx build --push` and the same GitHub
Actions layer cache as CI.

- Trigger (D-3): `workflow_run` of the `CI` workflow, `completed`, branch `main`, and only when its conclusion is
  `success`; plus `workflow_dispatch` with an input `sha` (40 hex characters) to deploy an existing commit again —
  this is the rollback.
- Job `images`: `permissions: contents: read, packages: write`; builds six images for `linux/amd64` (the VPS
  architecture; D-1 must confirm `x86_64`) tagged `<sha>`. No `latest` tag: what runs is always a named commit.
- Job `deploy`: `needs: images`, `environment: staging` (a GitHub environment; available on a public repository),
  `concurrency: deploy-staging` without cancelling a running deploy. It writes the SSH key and the pinned host key from
  environment secrets to files and runs `ssh deploy@<host> <sha>`. The forced command on the server decides what runs.
- Secrets in GitHub (environment `staging`): `STAGING_SSH_KEY` (a key made only for this), `STAGING_KNOWN_HOSTS` (the
  server's host key, copied once by the owner — no trust-on-first-use in CI), `STAGING_HOST`. No application secret
  is ever in GitHub.
- Workflow-level `permissions: contents: read`; the new workflow passes the existing "every action pinned by SHA"
  guard.

### 5.5 Deploy script (`deploy/staging/deploy.sh`)

Runs on the server as the `deploy` user; the only thing the CI key can execute.

1. Read the requested SHA from `SSH_ORIGINAL_COMMAND`; refuse anything that is not exactly 40 lowercase hex characters.
2. Take a database dump (`backup.sh pre-deploy <sha>`); stop if it fails.
3. Write `IMAGE_TAG=<sha>` into `/opt/faircourt/.env`, `docker compose pull`, `docker compose up -d --remove-orphans`.
   (`--remove-orphans` stops containers of services that are no longer in the file; it deletes no volume.)
4. Wait until every container is healthy (time limit), then a smoke check through Caddy: `GET /` answers 200 with the
   app's HTML, `GET /api/v1/auth/csrf` answers 200.
5. Record the deployed SHA and time in `/opt/faircourt/deployed.log`; exit non-zero on any failure so the workflow run
   is red. No automatic rollback and no automatic retry (AD-15 spirit: writes are not retried blindly): the owner
   decides and dispatches the previous SHA.

The first deploys are done by hand on the server (`IMAGE_TAG=… docker compose pull && docker compose up -d`) before the
workflow is switched on (research report A7).

### 5.6 Backups and restore test

- `deploy/staging/backup.sh <reason> [sha]`: `pg_dump -Fc` of the whole `faircourt` database through
  `docker compose exec -T postgres`, written to `/var/backups/faircourt/<UTC time>-<reason>[-<sha>].dump`, mode
  `0600`. Pruning keeps the last 14 nightly and the last 10 pre-deploy dumps (deleting older dumps is part of what the
  owner approves with this design).
- Nightly at 03:00 Vietnam time (before the 04:00 reboot window) by a systemd timer or cron entry from the runbook.
- `deploy/staging/restore-test.sh <dump>`: starts a throwaway Postgres container (same image, no published port, its
  own temporary volume), `pg_restore`s the dump, compares the row count of every table in `auth`, `player`,
  `playmatch`, `rating` with the live database, prints a table and exits non-zero on a difference, then removes the
  throwaway container and its volume (only those). Staging is quiet, so counts taken right after the dump are expected
  to match; a difference caused by activity in between is reported, not hidden.
- Off-site, encrypted copies: D-7.

### 5.7 Rules written down for later deploys

- Migrations stay backward compatible for one release ("expand, then contract"), so an older image can run on the
  newer schema and a rollback needs no restore.
- Never `docker compose down -v` on the server (deletes the database), same as the owner's hard rule locally.
- Rotate every secret the workflow can reach after any advisory about an action it uses (research report).

## 6. Components and files

| File | New / changed | Notes |
|---|---|---|
| `deploy/staging/compose.yaml` | new | §5.2 |
| `deploy/staging/env.example` | new | non-secret values only (`STAGING_HOST`, `IMAGE_TAG`, user names); the real `.env` lives only on the server |
| `deploy/staging/RUNBOOK.md` | new | §5.1, plus first manual deploy, rollback, restore test, rotating a secret |
| `deploy/staging/deploy.sh`, `backup.sh`, `restore-test.sh` | new | §5.5, §5.6 |
| `deploy/web/Dockerfile`, `deploy/web/Dockerfile.dockerignore`, `deploy/web/Caddyfile` | new | §5.3 |
| `.github/workflows/deploy-staging.yml` | new | §5.4 |
| `.github/dependabot.yml` | changed | add `docker` updates for `/deploy/web` so the Caddy and Node pins are watched |
| `postgres/init/02-service-roles.sh`, `scripts/db-roles.sh` | changed | `_FILE` fallback for the role passwords (§4) |
| Seeders in auth-, player-, playmatch-service; `application-staging.yaml` in auth-service | changed / new | only if D-5 = (b) |
| `compose.yaml`, `frontend/Dockerfile`, `backend/Dockerfile`, `.env.example` | unchanged | local development stays exactly as it is (AC-13) |

## 7. Frontend

No change to the app's code or copy. The web image is `npm run build` of the current frontend. No new copy string.

## 8. Security and privacy checklist

- [x] Identity derived from principal / guest cookie only — unchanged; `__Host-` cookies with `Secure` over HTTPS.
- [x] Service-level ownership checks — unchanged.
- [x] Response allowlists — unchanged; Caddy adds headers only.
- [x] CSRF on, no CORS change — one origin through Caddy.
- [x] No secrets or personal data in logs — no real personal data on staging at all (fake demo data, `noindex`);
  secrets only as files on the server; CI holds only the deploy key, host key and host name.
- [x] Only Caddy is reachable from the internet; health endpoints, Postgres and debug ports are not.
- [x] Client address trusted only from Caddy's network (AC-05).
- [x] Pre-deployment gate (L-01): HTTPS + `COOKIE_SECURE=true` + `__Host-` names + random `INTERNAL_TOKEN_SECRET` +
  demo password changed → in this feature; real SMTP → D-9; tile provider → D-8.

## 9. Test plan

Full Given / When / Then cases are written in `implement.md` at Gate 2. Planned coverage:

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | `curl -I https://<host>/` → 200, certificate issuer is Let's Encrypt (production CA); `curl -I http://<host>/` → redirect to https | HTTP (owner's machine) |
| TC-02 | AC-02 | port check of 22/80/443 and of 5432, 8080, 9090–9094 from outside; `grep ports:` in the staging Compose file | network + file |
| TC-03 | AC-03 | headers on `/`, on a deep link (`/g/<code>` reload → app, not 404) and on `/api/v1/auth/csrf`; report-only first, enforced after the clean browser pass | HTTP + browser |
| TC-04 | AC-04 | login and guest check-in over HTTPS → `__Host-fc_sid` / `__Host-fc_guest` with `Secure; HttpOnly; SameSite=Lax`; a write without the CSRF header → 403 | browser + `curl` |
| TC-05 | AC-05 | 11 logins in a minute from one address → 11th is `429`; same with a random forged `X-Forwarded-For` per request → still `429` | `curl` loop |
| TC-06 | AC-06 | `docker inspect` env of each container has no password or token; `docker history` of each image has none; `git grep` for the staging values finds nothing; a configtree placeholder (`INTERNAL_TOKEN_SECRET`) resolves from its file | server checks |
| TC-07 | AC-07 | demo host logs in with the new password; the public demo password is refused; seeded data are the fake demo rows | browser |
| TC-08 | AC-08 | a trivial merge to `main` → workflow green → `docker compose ps` shows the new SHA; dispatch with the previous SHA → previous images running; an invalid SHA string is refused by `deploy.sh` | GitHub Actions + server |
| TC-09 | AC-09 | dump exists after a deploy and after the nightly run; pruning keeps the configured number; `restore-test.sh` prints equal counts and exits 0 | server |
| TC-10 | AC-10 | `sshd -T` shows `permitrootlogin no`, `passwordauthentication no`; `ufw status`; unattended-upgrades and Docker log settings present; the CI key cannot open a shell | server |
| TC-11 | AC-11 | `docker stats` through the §0 demo under limits; no OOM kill; `docker inspect` shows `CapDrop`, `ReadonlyRootfs`, `User` as designed | server + local |
| TC-12 | AC-12 | `/acceptance-check` against the staging URL, six steps | browser + HTTP |
| TC-13 | AC-13 | local first run unchanged; `scripts/precommit.sh` → `PIPELINE OK` | local |

## 10. Open decisions and assumptions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Which VPS in Vietnam, which size? | See "D-1 provider check" below | **VinaHost Cheap-SSD4 (4 GB), monthly**: the only provider whose own page states both KVM and a 1-month minimum term, so the least money is locked in while learning; 8 GB (Cheap-SSD6) only if T02 shows 4 GB does not leave ≥ 0.5 GB spare. Second choice: P.A Việt Nam Cloud Server #2 (KVM, Docker and an Ubuntu 24.04 template stated; minimum term not verified). Before paying, the owner checks on the order page: Ubuntu 24.04 offered, data-centre city, and what an individual must provide to sign up (none of these was readable) |
| D-2 | Host name for staging (**revised by the owner 2026-12-11**: no domain for now; the server's IP address with a Let's Encrypt IP certificate, fallback Caddy's own certificate; see the feature decision log) | (a) buy the domain the product will use and run staging on `staging.<domain>` · (b) a free host name derived from the IP address (wildcard DNS services) · (c) a free dynamic-DNS subdomain | **(a)**: it is needed for production anyway (L-36), certificate limits are then our own and not shared, and nothing changes at launch. It pulls the `.vn` / `.com` choice of L-36 forward — the research report: `.com` first year 25.000 đ with 3-year registration, renewal 459.000 đ; `.vn` 450.000 / 512.000 đ at one registrar on 2026-12-10, VAT unclear. (b) and (c): whether their certificate limits are shared with every other user is **not verified** |
| D-3 | When is staging deployed? | (a) every commit on `main` whose CI is green, plus a button to deploy any earlier commit (rollback) · (b) only by the button | **(a)** after the first manual deploys: staging exists to show what `main` is; the button covers rollback |
| D-4 | Visibility of the images in GHCR | (a) public — the source is already public and the images hold no secret, the server pulls without logging in · (b) private, with a read-only token stored on the server | **(a)**: one secret fewer on the server; secrets reach containers only at run time |
| D-5 | How staging gets its fake demo data | (a) run staging with the `local` profile and a random demo password from a secret file (no code change, but a server runs a profile called "local") · (b) a new `staging` profile that the three seeders also accept, with **no default** demo password (start fails if the secret file is missing) | **(b)**: three one-line changes plus tests; the profile name says what it is, and production later simply does not set it, so the seed cannot reach production by copying staging settings |
| D-6 | Proxy-level rate limit (moved here by Security baseline D-1) | (a) not on staging: standard Caddy has no rate limiter ("This module does not come with Caddy"); the gateway's per-address limits and the global failed-login budget stay in force; decide again for production (L-36) · (b) a custom Caddy build with a community rate-limit module now | **(a)**: a custom build adds an unofficial dependency and a build step for an environment that holds only fake data |
| D-7 | Encrypted off-site backups (moved here by Security baseline D-1) | (a) dumps on the server + tested restore now; encrypted off-site copies (e.g. restic to object storage in Vietnam) with the production launch (L-36) · (b) off-site copies now as well | **(a)**: staging holds no real data, so an off-site copy protects nothing yet; the dump, prune and restore steps that matter are learned now |
| D-8 | Map tiles on staging (Game map gate: move to a provider whose terms allow public use before deployment) | (a) keep OpenStreetMap's tiles on staging — a handful of people, light use, attribution visible — and move before the production launch as L-36 already says · (b) move now | **(a)**: the gate is about public use; staging is `noindex` and used by the owner and a few testers. Recorded as an owner exception to that gate for staging only |
| D-9 | Mail on staging | (a) no mail: `MAIL_HOST` points to a name that does not resolve; reset requests answer as always, the send fails and is logged by error type only (existing behaviour of `ResetMailSender`); password reset cannot be completed on staging · (b) a real SMTP provider now | **(a)**: a mail provider, SPF/DKIM/DMARC and the legal question about a foreign mail processor all belong to L-36 |
| D-10 | Sprint placement | (a) S08 Deployment readiness, goal widened to "… and running on a staging server" · (b) a new sprint S09 Staging | **(a)**: same theme, and S08 has no other open feature |
| D-11 | Who sends HSTS | (a) Caddy, on every answer; the gateway setting stays `false` · (b) gateway for `/api`, Caddy for the page | **(a)**: one place, so the header is never doubled or missing |
| D-12 | Uptime monitoring | (a) none beyond the post-deploy smoke check; an outside monitor with the production launch (L-36) · (b) a scheduled GitHub Actions check | **(a)**: staging may be down without harm |

### D-1 provider check (2026-12-11)

Prices in VND per month, **VAT not included**, read on each provider's own page on 2026-12-11 (fetched by a research
agent; numbers from search summaries were not used). "—" = not stated or not readable on the page. Nothing here was
bought or tested; latency and support quality are not verified.

| Provider | ~4 GB plan | ~8 GB plan | Shortest term | KVM stated | Ubuntu 24.04 stated | Notes | Source |
|---|---|---|---|---|---|---|---|
| VinaHost | Cheap-SSD4: 4 vCPU, 4 GB, 80 GB SSD — 365.000 | Cheap-SSD6: 6 vCPU, 8 GB, 120 GB — 690.000 | 1 month | yes | — (Ubuntu listed, version not named) | +10 % VAT; 1 IPv4; paid weekly backup 60.000 / 100.000; `vinahost.vn/cloud-vps/` is a Cambodia product, not this one | vinahost.vn/thue-vps-gia-re/ |
| P.A Việt Nam | Cloud Server #2: 4 cores, 4 GB, 60 GB SSD — 320.000 | Cloud Server #4: 8 cores, 8 GB, 120 GB — 640.000 | — | yes | yes (template; also a Docker-on-Ubuntu template) | IPv4 + IPv6; weekly backup; 20 Mbps international | pavietnam.vn/vn/server/cloud-server |
| Vietnix (NVMe line) | NVME LINUX 2: 2 CPU, 4 GB, 40 GB NVMe — 520.000 | NVME LINUX 4: 4 CPU, 8 GB, 50 GB — 920.000 | 1 month | — | — | hosted at VNPT IDC; weekly backup kept 7 days; the cheaper SSD line (270.000 / 450.000) starts at 3 months | vietnix.vn/vps-nvme/, /vps-ssd/ |
| VNPT Cloud | SMC03: 2 vCPU, 4 GB, 20 GB SSD — 379.000 | SMC05: 4 vCPU, 8 GB, 40 GB — 759.000 | — | — | — | self-service console | cloud.vnpt.vn/dich-vu/cloud-server |
| Viettel IDC | CS1: 2 vCPU, 4 GB, 20 GB — 614.000 (or hourly) | CS3: 4 vCPU, 8 GB, 80 GB — 1.356.000 | monthly or hourly | — | — | trial button; north and south regions | viettelidc.com.vn/cloud-server |
| BizFly Cloud | Gói 4: 2 cores, 4 GB, 40 GB — 240.000 | Gói 5: 2 cores, 8 GB, 40 GB — 340.000 | — | — | — | cheapest, but the page says Cloud VPS suits servers that "không cần lưu trữ lâu dài" — a risk for a database; ask before choosing | bizflycloud.vn/cloud-vps |
| AZDIGI | X-Platinum 4 GB — 407.000 (3 months) | X-Platinum 8 GB — 539.000 (3 months) | 3 months | — | yes | | azdigi.com/x-platinum-vps |
| Nhân Hòa | NVMe Cloud VPS C, 4 GB — 321.000 | SSD Cloud Server B, 8 GB — 1.390.000 | — | — | yes | 50 % off from 12 months | nhanhoa.com |
| Not usable for comparison | FPT Smart Cloud (prices "Liên hệ", hidden data contradicts itself), CMC Cloud (disk not included in the price), Mắt Bão (prices rendered by script; minimum 3 months), Long Vân (page blocked), TinoHost (4 GB 639.000 monthly — dearer than the above) | | | | | | |

Object storage in Vietnam exists for a later off-site backup (D-7 b / L-36), e.g. BizFly Simple Storage 864 đ per
GB-month (HN1, HCM1), VNPT 900 đ, Viettel 1.000 đ (Gold) — same check, same date.

Assumptions:

- The VPS is `x86_64` (images are built for `linux/amd64` only). An ARM server would need a second platform in the
  build (the base images have `arm64`).
- The owner buys the server (no domain for now, D-2 revised 2026-12-11), creates the GitHub environment and its secrets, and runs the
  runbook; Claude writes the files and checks the evidence the owner pastes. Claude never receives a server password,
  private key or application secret.
- Pushing images to GHCR and deploying to the server are outward-facing actions; approving this design and the Gate 2
  plan is the confirmation for the runs listed there, and each first run is still announced in the conversation.

## 11. Out of scope

- Production server, real users, real personal data, launch checklist, domain mail (SPF / DKIM / DMARC), transactional
  mail provider, tile provider change, outside uptime monitor, encrypted off-site backups (if D-7 = a), proxy rate
  limit (if D-6 = a) → L-36.
- Public signup → L-33; Google sign-in → L-34; legal documents and the operator's legal form → L-35 / OD-38.
- Zero-downtime deploys: plain Compose on one machine restarts containers; a gap of seconds is accepted for staging.
- Coolify, Dokploy, Kubernetes and other deploy platforms: not used, so every step stays visible (L-32: "learns by
  doing").
