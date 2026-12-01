# F17 review — CI pipeline

## Reviewers

| Reviewer | Date | Scope | Verdict |
|---|---|---|---|
| `flow-reviewer` (fresh session) | 2026-12-01 | `git diff feature/responsive-a11y-polish` + uncommitted changes | MINOR_REWORK, 79/100; all override gates PASS or N/A |
| `scope-guardian` | 2026-12-01 | same | OK; 4 low (evidence and planning sync); no unapproved file, action, dependency, secret or deploy |
| `privacy-reviewer` | — | not run: no application code in the diff (design T04) | — |
| Owner | 2026-12-01 | first CI run of `feature/ci-pipeline` | reported green |

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | medium | `ci.yml` guards, migration step | On a push to `main` itself the guard diffs `origin/main...HEAD`, which is empty, so an edited applied migration pushed straight to `main` is not caught (the approved design says "main on push") | Proposed to the owner: on `push`, diff `github.event.before..HEAD` (fallback `origin/main` for a new branch). Goes beyond the approved design. Owner approved 2026-12-01; done in `ci.yml`, checked locally with simulated values and a temporary commit object | `FIXED` |
| 2 | low | `ci.yml` triggers | A branch with an open PR runs the pipeline twice per push (push ref and PR ref do not cancel each other) | Proposed to the owner: `push` only on `main` + `pull_request`, or accept. Owner chose push on `main` + PRs (2026-12-01) | `FIXED` |
| 3 | low | `ci.yml` guards | Stacked branches are compared with `main`; a migration added on the parent branch and edited on the child shows as `A` | Same gap as `scripts/precommit.sh`; kept | `ACCEPTED` |
| 4 | low | `ci.yml` guards regex | `.env.local` / `.env.production` would not be caught | Same as pipeline step 5, as designed; kept | `ACCEPTED` |
| 5 | low | `implement.md` deviations | `--build` on the frontend step and `timeout-minutes: 10` on guards were not recorded | Recorded under "Deviations from the design" | `FIXED` |
| 6 | low | `implement.md` AC-03 | Runner Docker Engine / Compose versions are not pinned | Stated in the AC-03 evidence | `FIXED` |
| 7 | low | `implement.md` TC-01 | No run link or duration recorded | Marked "owner-reported; run link and duration not recorded yet" | `FIXED` |
| 8 | medium | `implement.md` TC-05 | Pipeline not re-run on this branch | Run on 2026-12-01 in WSL: `PIPELINE OK` | `FIXED` |
| 9 | medium | TC-02 / TC-03 | Failing-format run and `faircourt_test` log line not read | TC-02 read through the public API 2026-12-01 (backend failed, others green; local `spotless:check` confirms the cause); branch deleted with the owner's OK. TC-03 log line still not read (log needs a login) | `FIXED` (TC-03 open) |
| 10 | low | planning sync | Feature README, board row and the "Files" table were stale | Updated 2026-12-01 | `FIXED` |
| 11 | low | `responsive-a11y-polish/README.md` | O-1 confirmation recorded for another feature on this branch | The owner chose the O-1 option in the conversation on 2026-11-30 (commit `b7217a8`); kept | `ACCEPTED` |

## Gate

- Pre-commit pipeline: `PASS` (2026-12-01, WSL)
- CI: green run 46393905253 (about 3 min); failing-format run 46565098913 failed in the backend job only
- Result: `PASSED`; AC-02's log line not read (GitHub log needs a login)
