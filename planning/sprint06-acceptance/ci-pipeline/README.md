# F17 — CI pipeline

| Field | Value |
|---|---|
| Sprint | S06 Acceptance (can be pulled earlier; depends only on F01) |
| Status | `DONE` |
| Blueprint | §7 ("GitHub Actions for build/tests when repository exists"), §17 ("CI runs backend tests and frontend build") |
| Depends on | F01 |
| Waiting for | — |
| Suggested branch | `feature/ci-pipeline` |
| Last updated | 2026-12-01 |

## Goal

Every push and pull request runs the same checks as the local pre-commit pipeline: backend `mvn verify` (incl. Spotless check and PostgreSQL integration tests) and frontend Prettier check + build.

## Scope

- In: one GitHub Actions workflow; PostgreSQL service container with a `faircourt_test` database; pinned action versions and images (no floating tags, §0); README badge or note.
- Out: deployment, secrets, release automation.

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | A push runs backend verify and frontend checks; a formatting error fails the run | GitHub Actions run link |
| AC-02 | Integration tests use a database whose name ends in `_test` | workflow file + run log |
| AC-03 | All images and actions pinned to exact versions | review |

## Decision log

- 2026-11-30 — Design drafted ([design.md](design.md)); waiting for Gate 1.
- 2026-11-30 — Gate 1 (spec) approved by the owner ("duyệt hết như đề xuất"): D-1 same Docker Compose commands as local; D-2 no E2E in CI now; D-3 throw-away failing branch (ask before deleting it); D-4 no badge. Status `APPROVED`.
- 2026-11-30 — Plan and test cases written ([implement.md](implement.md): T01–T04, TC-01…TC-05); waiting for Gate 2.
- 2026-11-30 — Gate 2 (plan) approved by the owner ("duyệt hết như đề xuất"): T01–T04, TC-01…TC-05; then stop and report. Status `IN_PROGRESS`.
- 2026-11-30 — Workflow built and pushed (`716037d`). First run result NOT VERIFIED: api.github.com unreachable from this machine. T03 (failing-format branch) waits until a run can be read. Stopped on owner request.
- 2026-12-01 — Owner reported the first CI run of `feature/ci-pipeline` green. T03: throw-away branch `ci-check-format` (`03eac36`, one mis-formatted line) pushed; its result is read by the owner. T04: fresh-session reviews started.
- 2026-12-01 — Owner decisions on review findings: (1) migration guard on a push to `main` compares with the commit before the push (fallback `main`); (2) triggers = push on `main` + every pull request (feature branches run CI once a PR is open); (3) `ci-check-format` may be deleted on GitHub and locally after the owner has checked its run.
- 2026-12-01 — Read the runs through the public GitHub API (`curl --ssl-no-revoke`: the Windows revocation check was what failed before). `ci-check-format` run failed only in the backend job at the `mvn clean verify` step, frontend and guards green; locally `spotless:check` on that commit fails on `RatingServiceApplication.java`. Branch `ci-check-format` deleted on GitHub and locally (owner OK). Owner merged PR #15 (up to `508039f`); the follow-up commits (review fixes, triggers, guard) need one more PR. Status `IN_REVIEW`.
- 2026-12-01 — Gate 3: owner merged the pull request and confirmed `DONE` ("đã merge PR, xác nhận DONE cả 6 feature"). Status `DONE`.
