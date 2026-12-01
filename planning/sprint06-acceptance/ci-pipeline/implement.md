# F17 implementation — CI pipeline

Design: [design.md](design.md) (`APPROVED` 2026-11-30)

Branch: `feature/ci-pipeline`, cut from `feature/responsive-a11y-polish` (review base = that branch).

## Tasks

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-01…AC-03 | **`.github/workflows/ci.yml`.** `on: push` (all branches) + `pull_request`; `permissions: contents: read`; `concurrency` per ref with cancel-in-progress; three jobs on `ubuntu-24.04`, `timeout-minutes: 30`, each starting with `actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1` (latest exact tag, looked up 2026-11-30 with `git ls-remote --tags`; `fetch-depth: 0` for the guard job) and `cp .env.example .env`. **backend**: `docker compose --profile test run --rm --build backend-test mvn -B clean verify`. **frontend**: `docker compose run --rm --no-deps frontend sh -c "npm ci && npm run format:check && npm test && npm run build"` if the container does not already install (checked at build; same command as precommit step 4 otherwise). **guards**: forbidden tracked files (`git ls-files` for `.env`, `.idea/`), migration guard (`git diff --name-status origin/<base>...HEAD -- '*/db/migration/*.sql'`, fail on M/D/R; base = PR base branch, or `main` on push). | `DONE` |
| T02 | AC-01, AC-02 | **First run.** Commit + push the branch → read the run with `git`-free means: the GitHub Actions page (owner) or the public API `https://api.github.com/repos/<owner>/<repo>/actions/runs?branch=feature/ci-pipeline` (no personal data sent); record status, duration and the `faircourt_test` line. Fix and re-push if a job fails (no weakening of checks). | `DONE` (owner read the run: green) |
| T03 | AC-01 | **Failing path (D-3).** Branch `ci-check-format` from this branch with one deliberately mis-formatted Java line → push → run must fail on `spotless:check`; record the link. Ask the owner before deleting the branch on GitHub. | `DONE` (run failed as expected; branch deleted with the owner's OK, 2026-12-01) |
| T04 | all | **Docs + review.** `implement.md` evidence; `.claude/flow/maps/index.md` (CI line); fresh-session `flow-reviewer` + `scope-guardian` (privacy not needed: no app code; run it anyway if time); `review.md`. | `DONE` (2026-12-01; two findings wait for the owner, see review.md) |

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
| `planning/README.md`, `planning/ROADMAP.md`, `planning/sprint06-acceptance/SPRINT.md`, feature `README.md`, `responsive-a11y-polish/README.md` | changed | status sync and decision log (planning workflow) |

Deleted files: none in the repo. The throw-away GitHub branch `ci-check-format` (T03) is removed only after the owner says yes.

## Commands executed

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-11-30 | Windows | `git switch -c feature/ci-pipeline` | PASS |
| 2026-11-30 | Windows | `git ls-remote --tags https://github.com/actions/checkout` | latest exact tag `v7.0.1` = `3d3c42e5aac5ba805825da76410c181273ba90b1` (lightweight tag) |
| 2026-11-30 | Windows (WSL push) | commit `716037d` + `git push -u origin feature/ci-pipeline` | PASS — GitHub should start the first CI run |
| 2026-11-30 | Windows + WSL | `curl https://api.github.com/repos/…/actions/runs?branch=feature/ci-pipeline` | FAIL: no connection (HTTP `000`) from this machine; the run result could not be read — owner reads it on the GitHub Actions page |
| 2026-12-01 | — (owner, GitHub Actions page) | first CI run of `feature/ci-pipeline` | owner reported "CI chạy xanh rồi" (green). Duration and the `faircourt_test` log line were not read by Claude |
| 2026-12-01 | Windows (Git Bash) | `curl https://api.github.com/` | FAIL: HTTP `000` again; still no API access from this machine |
| 2026-12-01 | Windows (Git Bash) | `git switch -c ci-check-format` from `feature/ci-pipeline` (`508039f`); one line in `RatingServiceApplication.java` changed to `SpringApplication.run(  RatingServiceApplication.class,args );`; commit `03eac36` | PASS (throw-away branch only; `feature/ci-pipeline` unchanged) |
| 2026-12-01 | WSL (SSH) | `git push -u origin ci-check-format` | PASS: new branch on GitHub. Its run result is read by the owner (expected: backend fails at `spotless:check`, frontend and guards green) |
| 2026-12-01 | WSL | `bash scripts/precommit.sh` on `feature/ci-pipeline` (with the doc changes above) | PASS: `PIPELINE OK`, exit 0 (TC-05) |
| 2026-12-01 | Windows (Git Bash) | guard range logic run locally with simulated values: push with known `before` → `before..HEAD`; all-zero `before`, unknown `before`, pull request → `origin/main...HEAD` | PASS (all four as expected) |
| 2026-12-01 | Windows (Git Bash) | temporary commit object (own index file, no branch, working tree unchanged) appending one line to `auth-service/.../V1__initial_schema.sql`; `git diff --name-status HEAD..<it> -- '*/db/migration/*.sql'` | PASS: `M …V1__initial_schema.sql` found, so the guard fails on it |
| 2026-12-01 | Windows (Git Bash) | `curl -v https://api.github.com/` | cause of the earlier `000`: schannel `CRYPT_E_NO_REVOCATION_CHECK`; with `--ssl-no-revoke` (certificate still checked, revocation lookup skipped) the public API answers |
| 2026-12-01 | Windows (Git Bash) | `curl --ssl-no-revoke …/actions/runs` and `…/actions/runs/46565098913/jobs` | first run `feature/ci-pipeline` @ `716037d`: success, 09:47:44 → 09:50:49 UTC (about 3 min), https://github.com/khoadeptrai199/faircourt/actions/runs/46393905253; PR #15 run @ `508039f`: success; `ci-check-format` @ `03eac36`: failure, https://github.com/khoadeptrai199/faircourt/actions/runs/46565098913, only the backend job failed, at step "mvn clean verify …"; frontend and guards success. The job log itself needs a login (HTTP 403), so the `spotless:check` line was not read there |
| 2026-12-01 | WSL | on `ci-check-format`: `docker compose --profile test run --rm --build --no-deps backend-test mvn -B -q spotless:check` | FAIL as expected: "rating-service: The following files had format violations: …RatingServiceApplication.java" (the same commit CI ran) |
| 2026-12-01 | WSL (SSH) | `git push origin --delete ci-check-format`; `git branch -D ci-check-format` | PASS (owner OK given 2026-12-01) |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01, TC-02, TC-05 | TC-01 `PASS` (run 46393905253, about 3 min); TC-02 `PASS` (run 46565098913: backend failed at the verify step, others green; local `spotless:check` on the same commit names the mis-formatted file); TC-05 `PASS` (2026-12-01, WSL) | owner report 2026-12-01; commands above |
| AC-02 | TC-03 | `NOT VERIFIED` (log line) | by configuration the job uses `backend-test` with `SPRING_DATASOURCE_URL …/faircourt_test` (`compose.yaml`); the job log needs a GitHub login (HTTP 403), so the line in the log was not read. Owner can open the "mvn clean verify" step of run 46393905253 |
| AC-03 | TC-04 | `PASS` (by reading) | `ci.yml`: `runs-on: ubuntu-24.04` in all three jobs; only `actions/checkout`, pinned by SHA `3d3c42e…` with `# v7.0.1`; images come only from the Dockerfiles and `compose.yaml`. Not pinned: the Docker Engine and Compose versions installed on the GitHub runner image (they can differ from local Compose v5.1.4) |

## Deviations from the design

- Frontend job: `docker compose run --rm --build --no-deps frontend …` adds `--build` compared with pipeline step 4, because a fresh CI runner has no built frontend image. The image installs `node_modules` at build, so no separate `npm ci` (closes the T01 note). Same checks, same pinned image.
- Owner-approved changes after review (2026-12-01): triggers are push on `main` + every pull request (was push on all branches); the migration guard on a push to `main` compares with the commit before the push (was `origin/main...HEAD`, empty on `main`). From now on a feature branch runs CI only once a pull request is open.
- Guards job: `timeout-minutes: 10` instead of the 30 min in design §3 / T01 (the job only runs `git` commands). Shorter limit, no check weakened.
