# S08 — Deployment readiness

| Field | Value |
|---|---|
| Status | `ACTIVE` |
| Goal | The application is safe enough to put on a server: hardened responses, rate limits, an audit trail of host actions, supply-chain checks in CI, and one database user per service; then it runs on a staging server in Vietnam over HTTPS with fake demo data, deployed from `main` (goal widened 2026-12-11, Staging deployment D-10) |
| Gate | Not a blueprint §17 gate (the MVP gates are closed with S06). Gate = the acceptance criteria of each feature in this sprint, plus the pre-deployment checklist in L-01 / L-31 being either met or explicitly listed as still open |
| Blueprint | §0 (keep CSRF on, cookie flags, no shortcuts), §7, §12, §13, §15 |
| Started / finished | 2026-12-10 / — |

Sprint created 2026-12-10 for step 2 of the approved order in [ROADMAP.md §4.1](../ROADMAP.md) (L-31 Security baseline). The sprint name and the placement of the feature in it were confirmed by the owner on 2026-12-10.

## Features

| ID | Feature | Status |
|---|---|---|
| F27 | [Security baseline](security-baseline/README.md) | `DONE` |
| F28 | [Staging deployment](staging-deployment/README.md) (placement in S08 approved 2026-12-11) | `IN_PROGRESS` |

## Demo at sprint end

1. `curl -i http://localhost:9090/api/v1/public/games/<code>` shows the hardened response headers; the HTML page shows the Content-Security-Policy in report-only mode in the browser console.
2. A loop of failed logins from one address gets `429` with a `Retry-After` header; a second address is still served until the global failed-login budget is reached.
3. The host approves a player and starts a match; `docker compose logs playmatch-service | grep audit` shows one line per action with the actor, the game and the request ID, and no names.
4. The CI run shows the dependency-scan job and the "every action pinned by commit SHA" guard green; Dependabot has opened its first pull requests.
5. `psql` as the `playmatch` application role can read `playmatch.game` and is refused on `auth.app_user`.
6. Open `https://<server IP>/` on a phone (no domain yet, owner decision 2026-12-11): padlock, the app loads, the demo host logs in with the staging demo password and runs the §0 demo.
7. Merge a small change to `main`: CI goes green, the "Deploy staging" run pushes the images and deploys; `deployed.log` on the server shows the new commit; dispatching the previous commit rolls back.
8. On the server, `restore-test.sh` on the latest dump prints equal row counts for every table.

## Gate evidence

| Gate item | Result (`PASS` / `FAIL` / `NOT VERIFIED`) | Evidence |
|---|---|---|
| F27 Security baseline acceptance criteria | `PASS` | feature `DONE`, PR #36 merged (security-baseline `implement.md`) |
| F28 Staging deployment AC-13 (local development unchanged) | `PASS` | staging-deployment `implement.md`, 2026-12-11 and 2026-12-14 (`PIPELINE OK`) |
| F28 Staging deployment AC-01…AC-12 | `NOT VERIFIED` | checked on a local dry run only (implement.md "Acceptance evidence"); need the staging server (owner: buy it, RUNBOOK steps 1–9) |
| Pre-deployment checklist L-01 / L-31 | `NOT VERIFIED` | open items in the ROADMAP L-01 status line 2026-12-14: real SMTP still open, demo seed still on for staging (fake data); the rest configured for staging, not yet run on a server |

## Notes and retro

- Items that need a real server (HSTS enforced over HTTPS, the proxy's own rate limit, encrypted off-site backups with a tested restore, the production Compose file) are deliberately left to the Staging deployment feature (L-32); this sprint writes the requirement and the configuration the proxy has to apply.
