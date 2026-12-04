# F24 design — CI dependency cache

Status: `APPROVED` (2026-12-02, by owner: D-1 a, D-2 a, D-3 a, D-4 a)

Branch: `feature/ci-dependency-cache`, cut from `planning/discovery-sprint-done` (both touch neighbouring board rows; merge that PR first).

## 1. Summary

**Now:** every CI run starts on a fresh GitHub runner without a Docker layer cache. The backend image's `deps` stage (`RUN mvn -B -q dependency:go-offline`) therefore downloads every Maven dependency from Maven Central on each run, and the frontend image runs `npm ci` from the npm registry on each run. On 2026-12-02 the backend job of PR `planning/game-map-done` failed before any test ran:

```text
Non-resolvable parent POM … spring-boot-starter-parent:pom:4.1.2 … from/to central (https://repo.maven.apache.org/maven2):
status code: 429, reason phrase: Too Many Requests (429)
```

**After:** the CI jobs build their images with BuildKit and keep the layers in the GitHub Actions cache (`type=gha`). A run with no `pom.xml` / `package-lock.json` change reuses the cached `deps` / `npm ci` layer and does not contact Maven Central or npm for it. A dependency change rebuilds that layer once; later runs reuse it again.

**Effect:** fewer rate-limit failures, faster jobs after the first run. The cost is two new third-party actions in CI and one CI-only Compose override file (§3, D-1, D-2).

Nothing changes for the owner's machines: `compose.yaml`, both Dockerfiles, `scripts/precommit.sh` and `.env.example` stay as they are.

## 2. Blueprint references

- §7: "GitHub Actions for build/tests when repository exists."
- §17: "CI runs backend tests and frontend build."
- §0: "Do not use floating `latest` image tags"; versions pinned → the new actions are pinned by commit SHA.
- CI pipeline design §4 (2026-11-30): "if the CI run shows that one is needed (for example a Docker build cache option), it is proposed first." This is that proposal.

## 3. Workflow change

Facts from the Docker documentation (read 2026-12-02: docs.docker.com/build/cache/backends/gha, compose-file/build, build/ci/github-actions/cache, docker/setup-buildx-action README):

- The `gha` cache needs `ACTIONS_RUNTIME_TOKEN` and `ACTIONS_RESULTS_URL` / `ACTIONS_CACHE_URL`. They "only get populated in a workflow context"; when `docker buildx` is called from a plain `run` step, "the variables must be manually exposed", and the docs suggest `crazy-max/ghaction-github-runtime` for that.
- The `gha` cache does not work with the default `docker` driver (unless the containerd image store is on). `docker/setup-buildx-action` creates a `docker-container` builder by default and switches to it (`use: true`).
- Compose `build.cache_from` / `cache_to` accept `type=gha[,KEY=VALUE]`. "Unsupported caches are ignored and don't prevent you from building images", so a wrong setting fails **silently**: the check in TC-01 must look for `CACHED` in the log, not only a green run.
- Minimum versions for the cache API v2: Buildx ≥ 0.21.0, BuildKit ≥ 0.20.0, Compose ≥ 2.33.1.
- A cache entry is visible only to the current branch, its base branch and the default branch. Without a distinct `scope`, builds overwrite each other's cache.

Not stated in the docs (checked in the build, TC-01…TC-03): whether `docker compose run --build` uses the selected buildx builder and honours `cache_from` / `cache_to` the way `docker compose build` does, and the Compose / Buildx versions on `ubuntu-24.04`.

Planned change in `.github/workflows/ci.yml`, jobs `backend` and `frontend` (job `guards` unchanged):

| Step | Value |
|---|---|
| New step 1 | `crazy-max/ghaction-github-runtime` v4.0.0, pinned to its commit SHA (exposes the two cache variables to later steps) |
| New step 2 | `docker/setup-buildx-action` v4.4.1, pinned to its commit SHA (builder with the `docker-container` driver, set as default) |
| New step 3 | `docker compose version` and `docker buildx version` (versions recorded in the log) |
| Changed step | the same command as today, with `-f compose.yaml -f compose.ci.yaml` |

SHAs are looked up at build time with `git ls-remote --tags` (as in the CI pipeline feature), not copied from a web page.

New file `compose.ci.yaml` (CI only; never in `COMPOSE_FILE` on the owner's machines):

```yaml
services:
  backend-test:
    build:
      cache_from: [type=gha,scope=backend-test]
      cache_to: [type=gha,scope=backend-test,mode=min]
  frontend:
    build:
      cache_from: [type=gha,scope=frontend]
      cache_to: [type=gha,scope=frontend,mode=min]
```

`mode=min` is enough: the `test` target is built `FROM deps`, so the `deps` layers are part of the exported image. `mode=max` (also exports layers of stages not in the final image) is not needed.

Permissions stay `contents: read`; no secret and no `ghtoken` is added.

If TC-01 shows that `docker compose run --build` does not use the cache, the fallback (D-3) is to build the image in a separate step with `docker buildx build --target test --cache-from … --cache-to … --load` and then call `docker compose … run --rm backend-test` without `--build`.

## 4. Data, API, services, frontend

None. No application code, migration, route or UI copy.

## 5. Domain rules

None.

## 6. Components

| File | New/changed | Notes |
|---|---|---|
| `.github/workflows/ci.yml` | changed | two new steps per Docker job, the version step, `-f compose.yaml -f compose.ci.yaml` |
| `compose.ci.yaml` | new | cache settings for `backend-test` and `frontend` |
| `planning/` files of this feature, board, sprint | changed | status and evidence |

## 7. Frontend

None. Copy table: none.

## 8. Security and privacy checklist

- [x] No identity, data or route change.
- [x] Two new third-party actions run in CI with the job's read-only token: each pinned by commit SHA (D-1). Checked: TC-10 in implement.md.
- [x] The cache holds only image layers built from the public repository (dependencies + source); no secret is in the image (`.env` is not copied into the images: `backend/.dockerignore` / `frontend/.dockerignore` to be checked in the build, TC-05). Checked: TC-11 in implement.md.
- [x] Permissions stay `contents: read`; fork pull requests stay read-only (a fork run may fail to write the cache; the build still passes).

## 9. Test plan

| TC | Covers | Case (given / when / then) | Layer |
|---|---|---|---|
| TC-01 | AC-01 | given a first run on the branch filled the cache, when a second commit changes no `pom.xml`, then the backend log shows the `dependency:go-offline` step as `CACHED` and the job is green | GitHub Actions log |
| TC-02 | AC-01 | same for the frontend job: `npm ci` step `CACHED`, job green | GitHub Actions log |
| TC-03 | AC-02 | given a `pom.xml` change (a throw-away commit, e.g. a comment in a pom, reverted afterwards with the owner's OK), then the `deps` step runs again and the job is green | GitHub Actions log |
| TC-04 | AC-03 | `bash scripts/precommit.sh` on WSL with the stack up → `PIPELINE OK`; `compose.yaml` and the Dockerfiles have no diff | WSL |
| TC-05 | AC-04 | workflow review: every `uses:` pinned by full SHA with a version comment; `permissions: contents: read`; no `secrets.` reference; `.env` excluded from both image builds | read |

## 10. Open decisions and assumptions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Add two third-party actions to CI (until now only `actions/checkout`)? | (a) `docker/setup-buildx-action` + `crazy-max/ghaction-github-runtime`, pinned by SHA · (b) only setup-buildx, and expose the two variables with an inline `actions/github-script` step · (c) none (drop the feature) | **(a)**: the way the Docker docs describe; both pinned; the second one is maintained by a Docker Buildx maintainer |
| D-2 | Cache the frontend image too? | (a) yes, same pattern, own scope · (b) backend only | **(a)**: same wiring, `npm ci` hits the registry on every run too |
| D-3 | If `docker compose run --build` ignores the cache settings | (a) separate `docker buildx build … --load` step, then `compose run` without `--build` · (b) stop and ask again | **(a)**, recorded as a deviation; no other change |
| D-4 | TC-03 needs a throw-away pom change on the branch, reverted afterwards | (a) do it (commit + revert on this branch, nothing deleted) · (b) skip, AC-02 `NOT VERIFIED` | **(a)** |

Assumption: GitHub's cache storage per repository is limited and old entries are evicted (the Docker docs say "stale cache entries" are removed; the exact size is on GitHub's "usage limits" page, not checked). Two scopes of a few hundred MB are expected to fit; if an entry is evicted, the next run simply downloads again.

## 11. Out of scope

- Maven retry / back-off settings (owner chose the layer cache only, 2026-12-02).
- Caching for local builds on the owner's machines (they already keep Docker layers and the `m2cache` volume).
- Running the end-to-end smoke test in CI (CI pipeline D-2, still "not now").
