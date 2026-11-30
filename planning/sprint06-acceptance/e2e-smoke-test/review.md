# F15 review — End-to-end smoke test + acceptance check

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `flow-reviewer` (fresh session) | 2026-11-30 | `git diff feature/host-assessment` + untracked files | MINOR_REWORK, 88/100; all override gates PASS or N/A; 1 medium (AC-03 waits for the owner's two checks), lows |
| `scope-guardian` | 2026-11-30 | same | evidence wording only (1 medium, lows); no scope, code or dependency problem |
| `privacy-reviewer` | 2026-11-30 | same | no issues found; 3 low + test gaps |
| Owner | — | — | §17 lines 8 and 9 (browser layout, two-minute demo) pending |

The reviewers ran once, interrupted by a usage limit and resumed. One fix round followed; it was checked by the smoke run and the pipeline, not by a second review.

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | medium | AC-03, §17 lines 8–9 | 320 px layout / readable states and the two-minute demo need a browser and the owner | Marked `NOT VERIFIED`; owner checks them or accepts NOT VERIFIED in `SPRINT.md` | `OPEN` (owner) |
| 2 | medium | `implement.md` §17 line 7 | "E2E swap path" cited although the swap branch runs only when the guest is not suggested | Wording fixed: evidence is `MatchConfirmIT`; whether the E2E branch ran is stated as not recorded | `FIXED` |
| 3 | low | step-6 evidence, `SPRINT.md` rows | "pages load" rested on HTTP 200 of the app shell; HTTP-level / fresh-game qualifiers missing | Wording fixed in `implement.md` and `SPRINT.md` | `FIXED` |
| 4 | low | AC-02 | Host must log in again after a restart (gateway sessions in memory) | Recorded as a limitation; owner to confirm the reading of §0 step 6 | `OPEN` (owner) |
| 5 | low | `HostGuestFlowE2E` step 9 | 403 checked by status only (a CSRF 403 would also pass) | Asserts `code = FORBIDDEN` | `FIXED` |
| 6 | low | test gap | Guest cookie on host routes not tested | New test `guestCookieAloneGets401OnHostRoutesAndNothingChanges` (401, board unchanged) | `FIXED` |
| 7 | low | failure labels, `Browser.login` | Bodies (ids, demo names) and the demo email in failure messages | Labels carry only status + error code; no email | `FIXED` |
| 8 | low | TC-09 bystander | Email rebuilt from the seeded display name | Map attendance → email kept from the join step | `FIXED` |
| 9 | low | `Browser.post/patch` | Body typed as `Object` | `JsonNode` | `FIXED` |
| 10 | low | TC-07 | "Not in two unreleased matches" sees one match per court only | Service-level check is `MatchConfirmIT`; noted | `ACCEPTED` |
| 11 | low | step-6 script | Scratch file, not committed, so the run is not repeatable from the repo | Commands and results recorded in `implement.md`; committing a script would be a new file (not planned) | `ACCEPTED` |
| 12 | info | test gaps | Member players' own `/me` after confirm, anonymous / other player on suggestions and finish, feedback by a non-participant | Covered by service ITs (`MyAssignmentIT`, access matrices, `FeedbackIT`); not in the E2E | `ACCEPTED` |

## Acceptance trace

| AC | Check | Verdict |
|---|---|---|
| AC-01 | `HostGuestFlowE2E` 11/11 twice, then 12/12 after the fix round | `PASS` |
| AC-02 | step-6 restart without `-v` | `PASS` (host logs in again) |
| AC-03 | §17 table: 7 PASS, 2 owner checks | `NOT VERIFIED` for lines 8–9 |
| AC-04 | precommit: e2e module skipped | `PASS` |

## Gate

- Pre-commit pipeline: `PASS` (2026-11-30, Windows PC, WSL, after the fix round)
- Result: `PASSED` for the code; AC-03 waits for the owner
- Not verified: §17 lines 8–9 (browser, demo)
