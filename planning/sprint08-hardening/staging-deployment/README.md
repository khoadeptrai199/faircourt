# F28 — Staging deployment

| Field | Value |
|---|---|
| Sprint | S08 Deployment readiness (placement approved 2026-12-11, D-10) |
| Status | `IN_PROGRESS` |
| Blueprint | §0 (HTTPS → `COOKIE_SECURE=true`, CSRF on, no shortcuts for the demo, the six acceptance steps), §7, §12, §15, §17 |
| Depends on | F27 (Security baseline), F17/F24 (CI), F18 (Service split) |
| Waiting for | Owner: T08 buy the server (no domain, decision 2026-12-11), T09 runbook steps 1–9. `IN_REVIEW` only after the server tasks T08–T14 are done (planning workflow: every task `DONE` / `SKIPPED`) |
| Suggested branch | `feature/staging-deployment` |
| Last updated | 2026-12-14 |

Docs: [design.md](design.md) · [implement.md](implement.md) (tasks, test cases, notes, evidence) · [review.md](review.md) (review rounds of 2026-12-14; a last round after the server tasks)

## Goal

The owner can open FairCourt over HTTPS on a server in Vietnam, filled with fake demo data only, and every merge to
`main` that passes CI is deployed there by GitHub Actions through the GitHub Container Registry and SSH, with a
database backup before each deploy and a restore that has been tested. The owner learns each step by doing it once by
hand before it is automated.

This is step 3 of the order the owner approved on 2026-12-10 (ROADMAP §4.1); the backlog item is L-32. It also takes
over the proxy-level items that the Security baseline moved here (F27 D-1) and the pre-deployment items listed in the
Security baseline review §3.

## Scope

- In: one VPS in Vietnam (OD-32) hardened by a written runbook; a staging Compose file in which only the reverse proxy
  publishes ports (80/443); Caddy with automatic HTTPS serving the built web app and forwarding `/api` to the gateway,
  with the app's Content-Security-Policy, HSTS and `noindex`; secrets as files with fresh random values; HTTPS cookie
  settings; the gateway trusting the forwarded client address only from Caddy; containers hardened (non-root where
  possible, no extra capabilities, memory limits); images built in CI and pushed to GHCR tagged by commit SHA; deploy
  over SSH with a key that can only run the deploy script; database dump before each deploy and nightly, with a tested
  restore; rollback by redeploying an older SHA; fake demo data only.
- Out: production launch, real users, production domain policy, transactional mail, SPF/DKIM/DMARC, map tile provider
  change → L-36; public signup → L-33; legal readiness → L-35; Kafka, performance and load tests → L-39; uptime
  monitoring service → L-36 (D-12); items the owner moves out in D-6 / D-7.

## Acceptance criteria (approved 2026-12-11)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | `https://<staging host>/` serves the app with a publicly trusted certificate; `http://` redirects to `https://`. Staging host = the server's IPv4 address (Let's Encrypt IP certificate) until a domain is bought; if Let's Encrypt issues none, the owner-approved fallback is Caddy's own certificate and this AC is then recorded as `FAIL (fallback in use)` (owner decision 2026-12-11) | `curl -I`, browser |
| AC-02 | From outside the VPS only ports 22, 80 and 443 answer; in the staging Compose file only the proxy has `ports:` | port check from the owner's machine + file check |
| AC-03 | The HTML page carries the agreed Content-Security-Policy (report-only first, then enforced when clean), `Strict-Transport-Security` and `X-Robots-Tag: noindex`; API answers keep the Security baseline headers | `curl -I` on `/` and on `/api/v1/auth/csrf` |
| AC-04 | Login over HTTPS sets `__Host-fc_sid` with `Secure`; guest check-in sets `__Host-fc_guest` with `Secure`; CSRF still required | browser devtools + `curl` |
| AC-05 | The gateway limits by the real client address: from one outside address the 11th login attempt in a minute gets `429`; a forged `X-Forwarded-For` from the client does not change the key | `curl` loop from the owner's machine |
| AC-06 | No secret is in git, in an image or in `docker inspect` environment output; every staging secret is a random value read from a file | `docker inspect` + image history + `git grep` |
| AC-07 | Staging holds fake demo data only, the demo password is not the public `.env.example` value, and the demo host can log in | login check + seed check |
| AC-08 | A merge to `main` with green CI ends with the new commit's images running on staging and the post-deploy smoke check green; dispatching the deploy with an older SHA rolls back | GitHub Actions run + `docker compose ps` |
| AC-09 | A database dump is written before every deploy and nightly, old dumps are pruned, and a restore into a throwaway container gives the same row counts per table | deploy log + restore script output |
| AC-10 | The VPS runbook is applied: SSH by key only, root login off, firewall 22/80/443, automatic security updates with a nightly reboot window, Docker log rotation | `sshd -T`, `ufw status`, config files |
| AC-11 | Containers run with memory limits and without extra capabilities; the whole stack fits the chosen VPS with headroom (measured with `docker stats`) | `docker stats` + `docker inspect` |
| AC-12 | The §0 acceptance demo (six steps) passes against staging | `/acceptance-check` against the staging URL |
| AC-13 | Local development is unchanged: `cp .env.example .env` → `docker compose up --build -d` still works on WSL, and the pre-commit pipeline is green | local run + `scripts/precommit.sh` |

## Design notes

See [design.md](design.md). No new API route, no new table, no new runtime dependency in the services and no new
GitHub Action: the new pieces are deployment files (`deploy/staging/`), one new workflow that uses only the actions CI
already pins, and one new image (Caddy + the built web app).

## Open decisions

All closed at Gate 1 (2026-12-11, owner approved every recommendation in design.md §10).

| ID | Question | Decision |
|---|---|---|
| D-1 | VPS provider and size | VinaHost Cheap-SSD4 (4 GB, KVM, monthly); 8 GB only if T02 shows 4 GB leaves less than 0.5 GB spare; P.A Việt Nam Cloud Server #2 as second choice. The owner checks Ubuntu 24.04, data-centre city and sign-up requirements on the order page before paying |
| D-2 | Staging host name | ~~(a) buy the product domain now, staging runs on `staging.<domain>`~~ → **revised 2026-12-11: no domain for now; staging runs on the server's IP address with a Let's Encrypt IP certificate (6-day, `shortlived` profile); fallback Caddy's own certificate (`TLS_ISSUER=internal`). Domain stays with the production launch (L-36)** |
| D-3 | Deploy trigger | (a) every `main` commit with green CI, plus a dispatch button for an earlier commit (rollback); first deploys by hand |
| D-4 | GHCR package visibility | (a) public |
| D-5 | Fake demo data on staging | (b) new `staging` profile accepted by the three seeders, no default demo password (start fails without the secret file) |
| D-6 | Proxy-level rate limit | (a) not on staging; decided again for production (L-36) |
| D-7 | Off-site encrypted backups | (a) dumps on the server + tested restore now; off-site with the production launch (L-36) |
| D-8 | Map tiles on staging | (a) keep OpenStreetMap tiles on staging only (owner exception to the Game map gate); move before production (L-36) |
| D-9 | Mail on staging | (a) no mail; password reset cannot be completed on staging |
| D-10 | Sprint placement | (a) S08 Deployment readiness, goal widened |
| D-11 | Who sends HSTS | (a) Caddy on every answer; gateway `faircourt.security.hsts` stays `false` |
| D-12 | Uptime monitoring | (a) only the post-deploy smoke check; an outside monitor with the production launch (L-36) |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-11 | Feature created as step 3 of the approved next-steps order (L-32); design written for Gate 1 | Owner, 2026-12-11 ("làm bước 3") |
| 2026-12-11 | Gate 1 (spec) approved by the owner: design.md as written, D-1…D-12 as recommended, including the new files under `deploy/` and the new workflow `deploy-staging.yml` (no new GitHub Action), the `_FILE` fallback in the two role scripts, the `staging` profile in the three seeders, the placement in S08 with its goal widened, pruning of old backup dumps on the server, and pushing images to GHCR and deploying to the staging server as listed in the plan | Owner, 2026-12-11 ("duyệt hết như đề xuất") |
| 2026-12-11 | Gate 2 (plan) approved by the owner: tasks T01–T16 and test cases TC-01…TC-20 in implement.md as written; status IN_PROGRESS | Owner, 2026-12-11 ("duyệt gate 2, bắt đầu implement") |
| 2026-12-11 | Memory limits kept at 512 MiB per Java service and Postgres, 128 MiB Caddy (implement.md N-1); local dry-run project and its volumes removed | Owner, 2026-12-11 ("đồng ý xoá dry run, giữ 512 MiB") |
| 2026-12-11 | D-2 revised: no domain for staging now (bought later, at the production launch L-36). Staging runs on the server's IPv4 address over HTTPS with a Let's Encrypt IP certificate (option A); fallback B = Caddy's own certificate if Let's Encrypt issues none. Plain HTTP was rejected. Changes: Caddyfile, staging compose, env.example, deploy.sh smoke check, RUNBOOK steps 0/9/10, AC-01, T08, TC-01 | Owner, 2026-12-11 ("duyệt A, fallback B") |
| 2026-12-14 | Review follow-ups approved as recommended: `X-Frame-Options: DENY` on the app pages now (the CSP's `frame-ancestors` works only once enforced); `deploy/staging/secrets/` added to `.gitignore`; the rollback button keeps deploying any commit on `main` without checking its CI result (only the owner can press it). Review fixes N-15 accepted with them | Owner, 2026-12-14 ("duyệt như đề xuất") |
| 2026-12-14 | Review round 2 proposals decided as recommended: Caddy alone on a new `egress` network, `edge` without internet access (done now); Caddy non-root and deploy by image digest moved to the production launch (L-36); `pids_limit` decided after measuring thread counts on the server (TC-11) | Owner, 2026-12-14 ("duyệt như đề xuất") |
