# F14 review — Host skill assessment

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `flow-reviewer` round 1 (fresh session) | 2026-11-30 | `git diff feature/match-feedback` + untracked files | BLOCKED, 80/100 — AI-agent gate failed on paperwork (player `ClockConfig.java` not recorded); medium: frontend error path swallowed failures |
| `flow-reviewer` round 2 (fresh session) | 2026-11-30 | same, after fix round 1 | APPROVE, 91/100, all override gates PASS; 1 medium (focus lost after Save), lows |
| `scope-guardian` | 2026-11-30 | same (before fix round 1) | 1 medium (same frontend error path), lows; no scope breach, no player-facing level or history, no unapproved route, dependency, config or copy |
| `privacy-reviewer` | 2026-11-30 | same (before fix round 1) | no issues found; 2 low |
| Owner | 2026-11-30 | finding 6 | option A approved ("duyệt hết như đề xuất"); browser check TC-16 pending |

Review-round limit (2) reached; the round-2 medium and two lows were fixed directly after it and checked by the pipeline and the full-flow script, not by a third review.

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | high (gate) | player `common/ClockConfig.java` | File outside the plan, not recorded | Recorded in the Files table and Deviations of `implement.md` | `FIXED` |
| 2 | medium | `HostBoardPage.tsx`, `AssessPanel.tsx` | A 400/404/503 on Save closed the panel and reset the mutation; the host saw nothing | Reset only on the host's Cancel/Escape; panel stays open with the error banner; board refreshes without the loading state; exhaustive switch on the mutation | `FIXED` |
| 3 | medium | `HostBoardPage.tsx` `onAssessSave` | After a successful Save the board reloaded (loading state), so focus fell to the page body instead of the row button (design §7) | `refreshBoard()` instead of `reload()` | `FIXED` |
| 4 | low | `AssessPanel.tsx` | Cancel enabled while saving | `disabled={saving}` | `FIXED` |
| 5 | low | tests | 300-character boundary not tested; POST status in `PlayerServiceAccessIT` not pinned | Exact 300 characters; POST pinned to 400 | `FIXED` |
| 6 | low | `AssessPanel.tsx` radio groups | Both groups use the panel title as accessible name; the status group needs its own name | Owner chose option A 2026-11-30: new string `hostBoard.statusLabel` = "How sure are you?" as the status group's `aria-label` | `FIXED` |
| 7 | low | playmatch `guest.PlayerClient` ↔ `assessment.BandStatus` | Package cycle | Left as is (moving the enum means removing a file; not done without consent) | `OPEN` (low, follow-up) |
| 8 | low | `AssessmentService.record` | LEFT / CLOSED checked without a lock across services; a "Mark as left" between check and write still stores the assessment | Accepted: no lock across an HTTP call; playmatch writes nothing | `ACCEPTED (recorded)` |
| 9 | low | player internal route | Trusts `reviewerUserId`/`gameId` in the body; protected by the private network only | Same pattern as the other internal routes; existing backlog item (move to the identity token); pre-deployment gate | `ACCEPTED (backlog)` |
| 10 | low | playmatch `SecurityConfig` | A comment sat above the wrong matchers | Moved | `FIXED` |
| 11 | low | `API Document/frontend.md` | Stale "(later: POST …/assessments)" | Removed | `FIXED` |
| 12 | info | `PlayerChip` | The "Observed"/"Confirmed" tag also shows on the host match-review page (shared chip) | Host-only page; told the owner | `ACCEPTED` |
| 13 | low | `PlaymatchServiceAccessIT` | New row covers no-token and wrong-method only; the token case is in `HostAssessmentIT` | Behaviour covered | `ACCEPTED` |

## Acceptance trace

| AC | Implementation | Test / check | Verdict |
|---|---|---|---|
| AC-01 | playmatch `AssessmentService` → player `SkillAssessmentService` (one transaction) | player + playmatch `HostAssessmentIT`, `MatchSuggestionsIT`; full flow 201, board `4/CONFIRMED`, DB row | `PASS` |
| AC-02 | `requireHost`, attendance scoped to the game | `HostAssessmentIT`, three access ITs; full flow 403 / 401 | `PASS` |
| AC-03 | validation in both services | `HostAssessmentIT` (both), full flow 400s | `PASS` |
| AC-04 | public and player answers unchanged | playmatch `HostAssessmentIT` TC-14; full flow `/me` and public page | `PASS` |
| AC-05 | LEFT / CLOSED → 409 before any call | `HostAssessmentIT`; full flow LEFT 409 | `PASS` |
| AC-06 | `AssessPanel`, `assess.ts`, `PlayerChip` | Vitest `assess.test.ts`; browser TC-16 not run | `NOT VERIFIED` (owner) |

## Gate

- Pre-commit pipeline: `PASS` (2026-11-30, Windows PC, WSL, dev stack running; last run after the round-2 fixes)
- `API Document` updated: yes (`README.md` stays empty by owner decision)
- Result: `PASSED` (no open high or medium finding)
- Not verified: TC-16 browser check (phone sheet, keyboard only, Escape, focus back to the row button)
