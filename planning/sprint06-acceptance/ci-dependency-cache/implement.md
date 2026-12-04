# F24 implementation — CI dependency cache

Design: [design.md](design.md) (`APPROVED` 2026-12-02: D-1 a, D-2 a, D-3 a, D-4 a)

Branch: `feature/ci-dependency-cache` (cut from `planning/discovery-sprint-done`; merged into `main` through PRs #24–#27; brought up to date with `main` before each new commit).

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-04 | `git fetch` + bring the branch up to date with `main` (pull-main rule). Look up the commit SHAs of the tags `v4.4.1` of `docker/setup-buildx-action` and `v4.0.0` of `crazy-max/ghaction-github-runtime` with `git ls-remote --tags` (annotated tag → use the peeled `^{}` commit). Record both in "Commands executed" | `DONE` (2026-12-02) |
| T02 | AC-01, AC-02 | Add `compose.ci.yaml` (design §3: `cache_from` / `cache_to` `type=gha`, scopes `backend-test` and `frontend`, `mode=min`) | `DONE` (2026-12-02) |
| T03 | AC-01, AC-02, AC-04 | Change `.github/workflows/ci.yml`, jobs `backend` and `frontend` only: after checkout add the github-runtime step, the setup-buildx step (both `uses: …@<sha> # vX.Y.Z`), a `docker compose version && docker buildx version` step; add `-f compose.yaml -f compose.ci.yaml` to the existing compose command. Header comment updated (cache, CI-only override). `guards` job unchanged | `DONE` (2026-12-02) |
| T04 | AC-03 | Local check on WSL: `docker compose -f compose.yaml -f compose.ci.yaml config` parses (the `gha` entries are only read, nothing is built with them locally); `bash scripts/precommit.sh` with the stack up → `PIPELINE OK`; `git diff main -- compose.yaml backend/Dockerfile frontend/Dockerfile scripts/ .env.example` empty | `DONE` (2026-12-02) |
| T05 | AC-01 | Stage, commit and push the branch (Gate 2 approval includes these CI-evidence commits and pushes on this branch; no Claude co-author). A push alone starts no run (CI runs on `pull_request`), so **the owner opens the PR** and run 1 starts. Read run 1 log via the public GitHub API (`curl --ssl-no-revoke`, job logs need a login → if not readable, the owner pastes the log lines or a screenshot) | `DONE` (2026-12-02) |
| T06 | AC-01 | Run 2: an empty-content commit that changes no `pom.xml` / `package-lock.json` (e.g. this `implement.md` with run 1 evidence) → check both Docker jobs show the dependency step `CACHED` | `DONE` (2026-12-03) |
| T07 | AC-01, AC-02 | If run 2 does not show `CACHED` because `compose run --build` ignored the cache (D-3 a): add a `docker buildx build … --cache-from/--cache-to type=gha,scope=… --load -t <compose image name>` step before the compose command and drop `--build` from it; record as a deviation; repeat T06. Otherwise `SKIPPED (not needed)` | `SKIPPED (not needed: compose run --build used the cache, run 2)` |
| T08 | AC-02 | D-4 (a): commit a comment-only change in `backend/pom.xml` → run 3 shows `dependency:go-offline` running again and the job green; then a revert commit (`git revert`, nothing deleted) → run 4 green | `DONE` (2026-12-03) |
| T09 | all | Evidence, deviations, status `IN_REVIEW` in the three places, run links recorded | `DONE` (2026-12-03) |

## Test cases

Oracle "docs" = Docker documentation read 2026-12-02 (design §3); "owner" = owner decision 2026-12-02; "CI pipeline" = existing behaviour from the CI pipeline feature.

| TC | Covers | Layer | Given | When | Then (status, body, rows, message) | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | GitHub Actions log | run 1 on the PR has finished green (cache written for scopes `backend-test` and `frontend`) | run 2 starts after a commit that changes no `pom.xml` and no `package-lock.json` | backend job: the build step `RUN mvn -B -q dependency:go-offline` is reported `CACHED`; no line `Downloading from central` / `Downloaded from central` before the test phase; job green | docs (BuildKit marks reused steps `CACHED`) |
| TC-02 | AC-01 | GitHub Actions log | same as TC-01 | same run 2 | frontend job: the step `RUN npm ci --no-audit --no-fund` is `CACHED`; job green | docs |
| TC-03 | AC-01 | GitHub Actions log | run 1 (empty cache) | the backend and frontend jobs run | both jobs green; the log shows the cache export (`exporting to GitHub Actions Cache` or equivalent) without an error; if export fails, the build still passes (failure recorded, not hidden) | docs |
| TC-04 | AC-01, AC-04 | GitHub Actions log | the version step | runs on `ubuntu-24.04` | Compose ≥ 2.33.1 and Buildx ≥ 0.21.0 printed (cache API v2 minimum); if lower → stop and ask | docs |
| TC-05 | AC-02 | GitHub Actions log | cache filled by run 2 | run 3 after a comment-only change in `backend/pom.xml` | backend `dependency:go-offline` step runs (not `CACHED`), job green; frontend `npm ci` still `CACHED` | docs (layer key includes the copied pom files) |
| TC-06 | AC-02 | GitHub Actions log | run 3 done | run 4 after `git revert` of that commit | backend job green (step may run again or hit the run-2 entry; both accepted); nothing deleted from git history | owner (D-4 a) |
| TC-07 | AC-03 | WSL | branch with `compose.ci.yaml` | `docker compose -f compose.yaml -f compose.ci.yaml config` | exit 0; the merged config shows `cache_from` / `cache_to` on `backend-test` and `frontend` only | docs (Compose file reference) |
| TC-08 | AC-03 | WSL | stack up | `bash scripts/precommit.sh` | `PIPELINE OK` | CI pipeline |
| TC-09 | AC-03 | git | branch vs `main` | `git diff main -- compose.yaml backend/Dockerfile frontend/Dockerfile scripts/ .env.example` | empty output; `.env.example` has no `COMPOSE_FILE` with `compose.ci.yaml` | design §1 |
| TC-10 | AC-04 | read | `ci.yml` after the change | read every `uses:` line, `permissions`, `secrets` | each `uses:` has a 40-hex SHA + `# vX.Y.Z` comment equal to T01's lookup; `permissions: contents: read` only; no `secrets.` reference; `guards` job unchanged | design §8, §0 pinning |
| TC-11 | AC-04 | read | `backend/.dockerignore`, `frontend/.dockerignore` | read | both list `.env` and `.env.*` (checked 2026-12-02: yes); build contexts are `./backend` and `./frontend`, the root `.env` is outside them, so no secret enters a cached layer | design §8 |

## Files

| File | Added / changed | Why |
|---|---|---|
| `compose.ci.yaml` | added | CI-only cache settings (T02) |
| `.github/workflows/ci.yml` | changed | runtime + buildx steps, version step, override file (T03; T07 only if needed) |
| `backend/pom.xml` | changed, then reverted | T08 throw-away comment (D-4 a); final content equal to `main` |
| planning files of this feature, board, sprint | changed | T09 |

Deleted files: none (deletions need explicit owner consent).

## Commands executed

Only commands that were actually run, with their real result.

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-02 | — | Gate 2 approved by the owner | — |
| 2026-12-02 | Windows (Git Bash) | `ls -a backend frontend`, `cat backend/.dockerignore frontend/.dockerignore` (planning) | both exclude `.env` and `.env.*` |
| 2026-12-02 | WSL | `git fetch origin` (SSH override); `git merge-base --is-ancestor 32afce0 origin/main` | PASS fetch; Discovery sprint PR not merged yet, so the branch stays on `planning/discovery-sprint-done` (no rebase) |
| 2026-12-02 | WSL | `git ls-remote --tags https://github.com/docker/setup-buildx-action.git refs/tags/v4.4.1*` | `f87e5991a6d7451dcb8d9637bfbc97413f497069` (lightweight tag, no `^{}` entry) |
| 2026-12-02 | WSL | `git ls-remote --tags https://github.com/crazy-max/ghaction-github-runtime.git refs/tags/v4.0.0*` | `04d248b84655b509d8c44dc1d6f990c879747487` (lightweight tag) |
| 2026-12-02 | WSL | `docker compose version`; `docker buildx version` (local, for reference only) | Compose v5.1.4, Buildx v0.34.1 |
| 2026-12-02 | WSL | `docker compose -f compose.yaml -f compose.ci.yaml --profile test config` (TC-07) | PASS: exit 0; `cache_from` / `cache_to` only on `backend-test` and `frontend` |
| 2026-12-02 | WSL | `git diff origin/main --stat -- compose.yaml backend/Dockerfile frontend/Dockerfile scripts/ .env.example`; `grep COMPOSE_FILE .env.example` (TC-09) | PASS: empty diff; no `COMPOSE_FILE` in `.env.example` |
| 2026-12-02 | WSL | `docker compose up -d`; `bash scripts/precommit.sh` (stack up, TC-08) | PASS: `PIPELINE OK` |
| 2026-12-02 | WSL | commit `0826011`, `git push -u origin feature/ci-dependency-cache` | PASS; owner opened PR #24 |
| 2026-12-02 | GitHub Actions | run 1, PR #24 (`pull_request`, run 46847312912) | PASS: backend, frontend, guards green; compose step backend 251 s, frontend 31 s; buildx setup step 12 s / 8 s |
| 2026-12-02 | Windows | `curl --ssl-no-revoke https://api.github.com/repos/…/actions/caches` after run 1 | cache written on `refs/pull/24/merge`: `index-backend-test-1-…`, `index-frontend-1-…` + 29 layer blobs, 455.3 MB (TC-03: export worked) |
| 2026-12-02 | GitHub Actions | owner merged PR #24 (`05060b0`); push run on `main` (run 46849860092) | PASS: all three jobs green; compose step backend 176 s, frontend 36 s. As the docs say, `main` cannot read the PR branch cache, so this run filled its own: `refs/heads/main` `index-backend-test-1-…`, `index-frontend-1-…` + 29 blobs, 455.3 MB |
| 2026-12-02 | Windows | `curl … /actions/runs/46849860092/logs` | HTTP 403: job logs need a signed-in user, so `CACHED` lines (TC-01, TC-02) and the version step (TC-04) cannot be read by Claude; the owner pastes them |
| 2026-12-02 | GitHub Actions | run 2, PR #25 (`pull_request`, run 46855037535, commit `28096b0`, no pom / lock change) | PASS: all jobs green; compose step backend 191 s (run 1: 251 s), frontend 16 s (run 1: 31 s) |
| 2026-12-02 | GitHub Actions | owner merged PR #25 (`a75300c`); push run on `main` (run 46855784054) | PASS: all jobs green; backend 151 s (first main run: 176 s), frontend 17 s (36 s) |
| 2026-12-03 | Windows | `curl … /actions/caches?per_page=100` after run 2 and the second main run | run 2 wrote only the two index entries on `refs/pull/25/merge` and **no new layer blob**; the second main run likewise only refreshed its two indexes; the 29 blobs on `refs/heads/main` are still the ones from 09:20 UTC. So both runs took every layer, including `dependency:go-offline` and `npm ci`, from the cache of `main` |
| 2026-12-03 | WSL | T08: commit `2638016` (one comment line in `backend/pom.xml`), push; owner opened PR #26 | PASS |
| 2026-12-03 | GitHub Actions | run 3, PR #26 (`pull_request`, run 47014619200, commit `2638016`) | PASS: all jobs green; backend compose step 202 s, frontend 15 s |
| 2026-12-03 | Windows | `curl … /actions/caches?per_page=100` after run 3 | run 3 wrote **11 new layer blobs, 138.6 MB** on `refs/pull/26/merge` (01:50 UTC, with the new `backend-test` index), where run 2 had written none: the pom change rebuilt the `deps` layer and the layers after it. Frontend step stayed at 15 s (no `npm ci` rebuild) (TC-05) |
| 2026-12-03 | GitHub Actions | owner merged PR #26 before the revert (`de35a68`); push run on `main` (run 47015251106) | PASS: green. `main` now holds the throw-away comment line; `main` cache grew to 40 blobs, 593.9 MB |
| 2026-12-03 | WSL | `git revert --no-edit 2638016` → `1c933c7`, push | PASS; `git diff a75300c -- backend/pom.xml` empty (pom equal to before the test). Needs a PR to reach `main` |
| 2026-12-03 | Windows | GitHub API (public, unauthenticated) | 403 rate limit twice (60 requests per hour, shared office IP); waited for the reset |
| 2026-12-03 | GitHub Actions | run 4, new PR (`pull_request`, run 47054482926, commit `0047199`, pom back to original) | **FAIL**: backend job, step "mvn clean verify…" exit 1 after 39 s (frontend, guards green). Log text not readable (403). Likely cause, not verified: the `main` cache index (mode=min, latest build only) pointed to the commented-pom layers, so the original `deps` layer was downloaded again and Maven Central may have answered 429 as on 2026-12-02 |
| 2026-12-03 | WSL | commit `b831ec9` (this evidence), pushed to start a new run on the same PR (no API token to re-run a job) | PASS |
| 2026-12-03 | GitHub Actions | run 4 retry, PR #27 (`pull_request`, run 47061268224, commit `b831ec9`) | PASS: all jobs green. Cache: 11 new layer blobs, 138.6 MB on `refs/pull/27/merge` (07:51 UTC) = the original-pom `deps` layer rebuilt and downloaded again (TC-06); the failed first attempt (07:01) wrote only the frontend index, so its backend build stopped before export |
| 2026-12-03 | GitHub Actions | owner merged PR #27 (`521b195`, throw-away comment gone from `main`); push run on `main` (run 47061968704) | PASS: all jobs green; backend 184 s, frontend 15 s |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01…TC-04 | `PASS` (owner-accepted 2026-12-03 on indirect evidence: TC-01 / TC-02 by cache entries and step times, the `CACHED` log lines were not read; TC-04 `NOT VERIFIED`) | runs 1, 2 and both main runs green; after the first fill, run 2 and the second main run added no new layer blob (cache API), and the compose step got faster (backend 251 → 191 s, frontend 31 → 16 s). The `CACHED` log lines and the runner Compose / Buildx versions were not read: job logs answer 403 without a login |
| AC-02 | TC-05, TC-06 | `PASS` | run 3 (comment in `backend/pom.xml`): 11 new layer blobs 138.6 MB, job green, frontend unchanged at 15 s; revert run (`b831ec9`): 11 new blobs again, job green. First revert attempt failed in the backend build (cause not read, logs 403; likely Maven Central 429, see Notes) |
| AC-03 | TC-07…TC-09 | `PASS` | merged config valid, cache only on `backend-test` / `frontend`; `PIPELINE OK`; no diff in `compose.yaml`, Dockerfiles, `scripts/`, `.env.example` |
| AC-04 | TC-10, TC-11 | `PASS` | every `uses:` pinned by 40-hex SHA with version comment equal to the `git ls-remote` lookup; `permissions: contents: read`; no `secrets.`; `guards` unchanged; both `.dockerignore` exclude `.env` / `.env.*` |

## Deviations from the design

- **T07 skipped**: `docker compose run --build` used the cache, so no separate buildx step.
- **`--progress plain`** added to both CI compose commands (internal, logging only): makes every BuildKit step, including `CACHED`, appear in the job log for TC-01 / TC-02.

## Notes

- **Known limit (from run 4):** the cache only helps runs whose `pom.xml` files match a cached build. Each scope keeps only its latest build (`mode=min`), so after a pom change (or a revert) the `deps` layer is downloaded again from Maven Central and a 429 can still fail that one run; a re-run fixes it. Covering that case too would need Maven retries or a dependency cache keyed by pom, which the owner set aside on 2026-12-02 (new decision needed).
- Main branch: the owner merged PR #26 before the revert, so `main` held the throw-away pom comment from 01:53 to 07:55 UTC (2026-12-03) until PR #27; comment only, no build effect.

- CI runs only on `pull_request` and pushes to `main` (CI pipeline, owner 2026-12-01), so evidence needs an open PR for this branch; the owner opens PRs by hand.
- Job logs on GitHub need a signed-in user; if Claude cannot read them, the owner pastes the relevant lines. A claim is recorded only from a log actually read.
