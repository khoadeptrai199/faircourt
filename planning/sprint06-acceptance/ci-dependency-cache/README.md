# F24 — CI dependency cache

| Field | Value |
|---|---|
| Sprint | S06 Acceptance |
| Status | `DONE` |
| Blueprint | §7, §17 (CI runs the backend tests and the frontend build) |
| Depends on | F17 (CI pipeline) |
| Waiting for | — |
| Suggested branch | `feature/ci-dependency-cache` |
| Last updated | 2026-12-04 |

Docs: [design.md](design.md) · [implement.md](implement.md) · [review.md](review.md)

## Goal

The CI backend job stops failing on Maven Central rate limits: dependencies are downloaded once and reused by later runs until a `pom.xml` changes.

## Scope

- In: Docker layer cache for the CI image builds (GitHub Actions cache), CI only; the backend `deps` stage (`dependency:go-offline`) is reused across runs; the frontend job may use the same pattern if the design shows it is the same wiring.
- Out: changes to `compose.yaml`, the `Dockerfile` or the owner's machines; Maven retry settings (owner chose the layer cache only, 2026-12-02); deployment or publishing of images.

## Acceptance criteria (draft until the design is APPROVED)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | A second CI run with no `pom.xml` change reuses the cached `deps` layer and does not run `dependency:go-offline` again | CI run log (cached step) |
| AC-02 | A `pom.xml` change rebuilds the `deps` layer and the run still passes | CI run log |
| AC-03 | Local runs on both machines are unchanged: `scripts/precommit.sh` and `docker compose` commands work as before | `bash scripts/precommit.sh` on WSL |
| AC-04 | No secret is added and permissions stay minimal; every new third-party action is pinned by commit SHA | workflow review |

## Design notes

Cause seen 2026-12-02 (PR `planning/game-map-done`, backend job): `Non-resolvable parent POM … spring-boot-starter-parent:pom:4.1.2 … status code: 429, reason phrase: Too Many Requests`. A fresh runner has no Docker layer cache, so the `deps` stage downloads every dependency on each run. Expected wiring (to be checked against the docker/setup-buildx-action and Docker Compose documentation before the design is written): `docker/setup-buildx-action` (pinned by SHA) plus a CI-only Compose override file with `build.cache_from` / `cache_to` of type `gha`. Not verified yet.

## Open decisions

| ID | Question | Status |
|---|---|---|
| D-1 | Two third-party actions in CI (setup-buildx, github-runtime), pinned by SHA | DECIDED (a) 2026-12-02 |
| D-2 | Cache the frontend image too | DECIDED (a) 2026-12-02 |
| D-3 | Fallback if compose run --build ignores the cache | DECIDED (a) 2026-12-02 |
| D-4 | Throw-away pom change + revert for TC-03 | DECIDED (a) 2026-12-02 |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-02 | Created after a CI 429 failure from Maven Central. Owner chose the Docker layer cache (not Maven retry), tracked as a new feature in S06 | conversation 2026-12-02 |
| 2026-12-02 | Design drafted ([design.md](design.md)): gha layer cache via a CI-only compose.ci.yaml; waiting for Gate 1 | /feature |
| 2026-12-02 | Gate 1 (spec) approved by the owner: D-1 (a) docker/setup-buildx-action v4.4.1 + crazy-max/ghaction-github-runtime v4.0.0, pinned by SHA; D-2 (a) frontend cached too; D-3 (a) separate buildx --load step if compose run --build ignores the cache; D-4 (a) throw-away pom commit + revert on the branch. Status APPROVED | conversation 2026-12-02 |
| 2026-12-02 | Plan written ([implement.md](implement.md)): T01–T09, TC-01…TC-11; waiting for Gate 2 | /feature |
| 2026-12-02 | Gate 2 (plan) approved by the owner: T01–T09, TC-01…TC-11, including Claude committing and pushing the CI-evidence commits on this branch (run 1, evidence commit, comment-only pom commit + git revert); the owner opens the PR. Status IN_PROGRESS | conversation 2026-12-02 |
| 2026-12-03 | Built T01–T09 (T07 skipped, not needed): PRs #24–#27 green; cache reused without pom change (run 2: no new layer), pom change rebuilt the deps layer (runs 3, 4); first revert run failed once (likely 429, re-run green); PIPELINE OK locally. Status IN_REVIEW | [implement.md](implement.md) |
| 2026-12-03 | Review: scope-guardian CHANGES NEEDED (2 medium: AC-01 PASS without the design's `CACHED` log oracle; stray text on implement.md line 1), privacy-reviewer no issues (2 low). Status CHANGES_REQUESTED | [review.md](review.md) |
| 2026-12-03 | Owner accepted the review recommendations: AC-01 PASS on the cache-API evidence (TC-04 stays NOT VERIFIED), no BuildKit image pin, `--progress plain` kept. Findings 2–5 fixed in docs. Review result PASSED. Status IN_REVIEW, waiting for Gate 3 | conversation 2026-12-03, [review.md](review.md) |
| 2026-12-04 | Gate 3: owner merged PR #29 and confirmed DONE ("merged, mark ci dependency cache done"). Status DONE; S06 closed again | conversation 2026-12-04 |
