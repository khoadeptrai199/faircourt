# F17 implementation — CI pipeline

Design: [design.md](design.md) (`APPROVED` 2026-11-30)

Branch: `feature/ci-pipeline`, cut from `feature/responsive-a11y-polish` (review base = that branch).

## Tasks

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-01…AC-03 | **`.github/workflows/ci.yml`.** `on: push` (all branches) + `pull_request`; `permissions: contents: read`; `concurrency` per ref with cancel-in-progress; three jobs on `ubuntu-24.04`, `timeout-minutes: 30`, each starting with `actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1` (latest exact tag, looked up 2026-11-30 with `git ls-remote --tags`; `fetch-depth: 0` for the guard job) and `cp .env.example .env`. **backend**: `docker compose --profile test run --rm --build backend-test mvn -B clean verify`. **frontend**: `docker compose run --rm --no-deps frontend sh -c "npm ci && npm run format:check && npm test && npm run build"` if the container does not already install (checked at build; same command as precommit step 4 otherwise). **guards**: forbidden tracked files (`git ls-files` for `.env`, `.idea/`), migration guard (`git diff --name-status origin/<base>...HEAD -- '*/db/migration/*.sql'`, fail on M/D/R; base = PR base branch, or `main` on push). | `DONE` |
| T02 | AC-01, AC-02 | **First run.** Commit + push the branch → read the run with `git`-free means: the GitHub Actions page (owner) or the public API `https://api.github.com/repos/<owner>/<repo>/actions/runs?branch=feature/ci-pipeline` (no personal data sent); record status, duration and the `faircourt_test` line. Fix and re-push if a job fails (no weakening of checks). | `TODO` |
| T03 | AC-01 | **Failing path (D-3).** Branch `ci-check-format` from this branch with one deliberately mis-formatted Java line → push → run must fail on `spotless:check`; record the link. Ask the owner before deleting the branch on GitHub. | `TODO` |
| T04 | all | **Docs + review.** `implement.md` evidence; `.claude/flow/maps/index.md` (CI line); fresh-session `flow-reviewer` + `scope-guardian` (privacy not needed: no app code; run it anyway if time); `review.md`. | `TODO` |

## Test cases

| TC | Covers | Layer | Given / When | Then | Oracle |
|---|---|---|---|---|---|
| TC-01 | AC-01 | CI | push of `feature/ci-pipeline` | backend, frontend and guards jobs succeed; run URL + duration recorded | §17 "CI runs backend tests and frontend build" |
| TC-02 | AC-01 | CI | push of `ci-check-format` with a mis-formatted line | backend job fails at `spotless:check`; other jobs unaffected | design §1 |
| TC-03 | AC-02 | CI log | backend job log | datasource URL ends in `/faircourt_test` | `compose.yaml` backend-test |
| TC-04 | AC-03 | review | workflow file | runner `ubuntu-24.04`, checkout pinned by commit SHA (+ tag comment); no other action; images only from pinned Dockerfiles / compose | §0 pinned versions |
| TC-05 | AC-01 | local | `bash scripts/precommit.sh` | still PASS (the workflow adds a file only) | regression |

## Files

| File | Added / changed | Why |
|---|---|---|
| `.github/workflows/ci.yml` | added | T01 |
| `.claude/flow/maps/index.md` | changed | T04 |
| `planning/sprint06-acceptance/ci-pipeline/review.md` | added | T04 |

Deleted files: none in the repo. The throw-away GitHub branch `ci-check-format` (T03) is removed only after the owner says yes.

## Commands executed

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-11-30 | Windows | `git switch -c feature/ci-pipeline` | PASS |
| 2026-11-30 | Windows | `git ls-remote --tags https://github.com/actions/checkout` | latest exact tag `v7.0.1` = `3d3c42e5aac5ba805825da76410c181273ba90b1` (lightweight tag) |
| 2026-11-30 | Windows (WSL push) | commit `716037d` + `git push -u origin feature/ci-pipeline` | PASS — GitHub should start the first CI run |
| 2026-11-30 | Windows + WSL | `curl https://api.github.com/repos/…/actions/runs?branch=feature/ci-pipeline` | FAIL: no connection (HTTP `000`) from this machine; the run result could not be read — owner reads it on the GitHub Actions page |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01, TC-02, TC-05 | `NOT VERIFIED` | not built yet |
| AC-02 | TC-03 | `NOT VERIFIED` | not built yet |
| AC-03 | TC-04 | `NOT VERIFIED` | not built yet |

## Deviations from the design

- none
