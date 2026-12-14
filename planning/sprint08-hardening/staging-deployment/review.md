# F28 review — Staging deployment

Two review rounds ran on 2026-12-14 while the server tasks (T08–T14) were still open, so this is not the Gate 3
review yet: a last round covers the changes made on the server. Each round used fresh reviewer agents that had not
written the code.

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` (round 1) | 2026-12-14 | `git diff origin/main` (workflow, Dependabot, runbook, planning) and the merged work since `5d19562` | 1 medium, 6 low/info; no scope, dependency or deletion problem |
| `privacy-reviewer` (round 1) | 2026-12-14 | all feature files as they were then | no high; 2 medium, 7 low |
| `scope-guardian` (round 2) | 2026-12-14 | `git diff 5d19562` up to `53f0809` plus uncommitted planning edits | OK; 6 low documentation findings |
| `privacy-reviewer` (round 2) | 2026-12-14 | `git diff 5d19562 53f0809` plus working tree | no high; 1 medium, 7 low, 3 info |
| Owner | — | — | pending (Gate 3, after the server tasks) |

## Findings

Round 1 (fixes in `implement.md` N-15 and N-16; owner decisions 2026-12-14):

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1-1 | medium | `deploy/staging/compose.yaml` | Gateway trusted the whole edge /28 including the bridge gateway `.1`; with ports published on IPv6 too, Docker's userland proxy would give every IPv6 client one shared rate-limit key | Caddy fixed at `172.28.10.2`, gateway trusts only that; ports IPv4 only | `FIXED` |
| 1-2 | medium | workflow, RUNBOOK step 10 | Image tags can be overwritten; the hand push from WSL could ship uncommitted code under a `main` SHA | Images only from the workflow; hand push and personal token removed | `FIXED` (digest pinning: see 2-5) |
| 1-3 | medium | workflow | Cache `mode=min` kept only the final image, not the Maven / npm stages | `mode=max` | `FIXED` |
| 1-4 | low | Caddyfile | No framing protection while the CSP is report-only | `X-Frame-Options DENY` on pages | `FIXED` (owner 2026-12-14) |
| 1-5 | low | compose | `internal` network had internet access | `internal: true` | `FIXED` |
| 1-6 | low | compose | Caddy root file system writable | `read_only` + `tmpfs /tmp`, `skip_install_trust` | `FIXED` |
| 1-7 | low | `.gitignore` | `deploy/staging/secrets/` not ignored | added | `FIXED` (owner 2026-12-14) |
| 1-8 | low | workflow | Job token kept in `.git/config` | `persist-credentials: false` | `FIXED` |
| 1-9 | low | workflow | Only the deploy job serialised; dispatch from any branch's workflow file | workflow-level concurrency; dispatch only from `main` | `FIXED` |
| 1-10 | low | workflow | Missing `STAGING_HOST` only a notice; could hide a deleted secret | warning | `FIXED` |
| 1-11 | low | workflow | Dispatch can deploy a `main` commit whose CI was red | kept: only the owner can press it | `ACCEPTED (owner 2026-12-14, rollback stays simple)` |

Round 2 (fixes in `implement.md` N-17):

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 2-1 | medium | workflow | Automatic runs deployed whichever CI run finished last, so an older commit could land after a newer one (also on a CI re-run) | automatic runs build and deploy only the current tip of `main`; others end with a notice | `FIXED` |
| 2-2 | low | workflow / RUNBOOK | A waiting rollback can be replaced by a newer run | RUNBOOK step 11: check the rollback run finished green | `FIXED` (documented) |
| 2-3 | low | `deploy.sh` | No lock against two deploys at once (manual path) | `flock` on `.deploy.lock`, exit 75 when busy | `FIXED` |
| 2-4 | low | `deploy.sh` | `.env` got the new tag before the deploy succeeded | tag passed through the environment; `.env` written only after the smoke check | `FIXED` |
| 2-5 | low | workflow | Any `imagetools inspect` error led to a rebuild that overwrites the tag; deploys pull by tag, not digest | only "not found" builds, other errors stop the run. Deploy by digest: proposed for the production launch | `FIXED` (part) / `ACCEPTED (owner 2026-12-14: deploy by digest at the production launch, L-36)` |
| 2-6 | low | compose / web image | Caddy runs as uid 0 inside the container | proposal: non-root with high internal ports (needs a redirect-port check) | `ACCEPTED (owner 2026-12-14: revisit at the production launch, L-36)` |
| 2-7 | low | compose | Gateway has internet access through `edge`; only Caddy needs it | `edge` `internal: true`; new `egress` network for Caddy only (published ports, certificate orders) | `FIXED` (owner 2026-12-14, N-18) |
| 2-8 | low | RUNBOOK fallback | Click-through warnings on the fallback certificate hide a man-in-the-middle | RUNBOOK: compare the certificate fingerprint once per device; keep the fallback short | `FIXED` (documented) |
| 2-9 | info | `postgres/init/02-service-roles.sh` | A failing `ALTER ROLE … PASSWORD` would be logged with its text | not changed (base64 values cannot break the quoting) | `ACCEPTED (detail, no failure path)` |
| 2-10 | info | compose | No `pids_limit` | measure thread counts on the server first (TC-11), then decide | `ACCEPTED (owner 2026-12-14: decide after the server measurement)` |
| 2-11 | info | implement.md TC-05 | `curl -6` cannot reach Caddy with IPv4-only ports | TC-05 now expects "refused" | `FIXED` |
| 2-12 | low | docs (scope round 2) | RUNBOOK dry-run section without "ask first"; stale status lines; gate column value; ROADMAP overclaim | all corrected | `FIXED` |

## Acceptance trace

See `implement.md` → "Acceptance evidence": AC-13 `PASS` (local); AC-01…AC-12 `NOT VERIFIED` until the server tasks
run (each has its local dry-run evidence noted).

## Gate

- Pre-commit pipeline: `PASS` (2026-12-14, Windows / WSL, on `53f0809`; later edits touch only `deploy/`, the
  workflow and docs, which the pipeline does not build or test)
- README / `API Document` updated: no (README stays empty by owner decision; no API change)
- Result: not final — server tasks T08–T14 and the last review round pending
- Not verified: everything on the server; the workflow has never run; actionlint and shellcheck not run
