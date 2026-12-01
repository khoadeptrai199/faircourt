# F17 design — CI pipeline

Status: `APPROVED` (2026-11-30, by owner: all recommendations)

Branch: `feature/ci-pipeline`, cut from `feature/responsive-a11y-polish` (review base = that branch).

## 1. Summary

Today the checks run only on the owner's machines (`scripts/precommit.sh` in WSL or on the Mac). Nothing checks a push on GitHub.

After this feature one GitHub Actions workflow, `.github/workflows/ci.yml`, runs on every push and pull request:

- **backend** — `mvn -B clean verify` in the existing `backend-test` container (unit + PostgreSQL integration tests on `faircourt_test`, Spotless check);
- **frontend** — `npm run format:check && npm test && npm run build` in the existing frontend container;
- **guards** — no `.env` / `.idea/` committed; no applied Flyway migration changed (same check as pipeline step 6, against the PR base).

It uses the **same Docker Compose commands** as `scripts/precommit.sh`, so the pinned versions (Java, Node, PostgreSQL images in the Dockerfiles and `compose.yaml`) are the same in CI and locally. The run needs a `.env`: the workflow copies `.env.example` (development-only values, already public in the repo). No secret is added to GitHub.

The format steps that **rewrite** files (`spotless:apply`, `prettier --write`) are not run in CI; CI only checks (`spotless:check` inside `verify`, `format:check`). A badly formatted push fails.

## 2. Blueprint references

- §7: "GitHub Actions for build/tests when repository exists."
- §17: "CI runs backend tests and frontend build."
- §0: "Do not use floating `latest` image tags"; versions pinned.
- Open decision "CI: add a GitHub Actions workflow" (roadmap): recommendation "tests + build only, no deploy".

## 3. Workflow

| Item | Value |
|---|---|
| File | `.github/workflows/ci.yml` (new; the only new file) |
| Triggers | `push` on `main`, `pull_request` (changed 2026-12-01 by the owner from "push on all branches", to avoid two runs per push on a branch with an open PR) |
| Runner | `ubuntu-24.04` (pinned image name, not `ubuntu-latest`) |
| Jobs | `backend` (compose `backend-test`: `mvn -B clean verify`), `frontend` (compose `frontend`: format check, Vitest, build), `guards` (forbidden files, migration guard: PR → against the PR base; push to `main` → against the commit before the push, fallback `main`; owner 2026-12-01) — run in parallel |
| Actions | only `actions/checkout`, pinned to an exact version (looked up at build time with `git ls-remote --tags`, not guessed); no other marketplace action |
| Setup | `cp .env.example .env` |
| Concurrency | a newer push on the same branch cancels the older run |
| Timeout | 30 min per job |
| Permissions | `contents: read` only |

Expected run time: not measured yet (first run records it).

## 4. Data, API, frontend

None. No change to services, compose or Dockerfiles is planned; if the CI run shows that one is needed (for example a Docker build cache option), it is proposed first.

## 5. Security

- Read-only token (`permissions: contents: read`); no secrets; no deploy.
- `.env.example` holds only development values (the owner made the local `INTERNAL_TOKEN_SECRET` public on purpose, Host board review 2026-11-26); the pre-deployment gate (random secret, Secure cookies, real SMTP) is unchanged.
- Pull requests from forks get the same read-only run.

## 6. Test plan (draft)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | push of this branch → all three jobs green; run link recorded | GitHub Actions |
| TC-02 | AC-01 | a deliberately mis-formatted commit on a throw-away branch → the run fails on the format check; branch then removed (with owner OK) | GitHub Actions |
| TC-03 | AC-02 | run log shows `faircourt_test` as the test database | run log |
| TC-04 | AC-03 | workflow file review: every action and runner pinned; images come from the pinned Dockerfiles / compose | review |

## 7. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | How CI runs the checks | (a) the same Docker Compose commands as local · (b) native `setup-java` / `setup-node` + a Postgres service container | **(a)**: one definition of versions, identical to local; slower first build, acceptable |
| D-2 | Run the end-to-end smoke test in CI too? | (a) not now · (b) yes: start the whole stack in CI and run `-Pe2e` | **(a)** for now: doubles the run time; add later if wanted |
| D-3 | TC-02 needs a throw-away branch with a broken commit, deleted afterwards | (a) do it (I ask before deleting the branch) · (b) skip, check the failing path by reading | **(a)** |
| D-4 | README badge | none (README stays empty by your decision) | none |

## 8. Out of scope

- Deployment, releases, secrets.
- macOS runner (the Mac is checked by the owner locally).
- E2E smoke in CI (D-2).
