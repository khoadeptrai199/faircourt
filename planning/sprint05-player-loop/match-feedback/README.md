# F13 — Match-fit feedback

| Field | Value |
|---|---|
| Sprint | S05 Player loop |
| Status | `DONE` |
| Blueprint | §4 ("Too easy / About right / Too hard", feedback on the match, not on a person), §12 (`match_feedback`), §13 (`POST /sessions/{sessionId}/me/feedback`), §16 (not a public statistic) |
| Depends on | F12 |
| Waiting for | — |
| Suggested branch | `feature/match-feedback` |
| Last updated | 2026-12-01 |

## Goal

After a finished match, a participant answers one tap: Too easy / About right / Too hard. One answer per player per match.

## Scope

- In: POST with `matchId` (or `matchNo` per OD-16) and `fit`; check the caller took part in that FINISHED match of this session; insert one row (primary key prevents a second); "How was the match?" prompt on My game.
- Out: showing feedback statistics (pilot metrics are read by the owner from the DB, §8).

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Participant of a finished match → 201 | IT |
| AC-02 | Non-participant → 404 (design D-4); anonymous → 401 | `AccessMatrixIT` |
| AC-03 | Match not finished → 409; second answer → 409 `STATE_CONFLICT` | IT |
| AC-04 | Invalid `fit` → 400 | IT |
| AC-05 | Prompt appears once after finish and disappears after answering | visual |
| AC-06 | `/me` shows `feedbackDue` (own last finished, unanswered match) and `null` after the answer, after a cancelled match, while in a new match, or when rating-service is down | IT |
| AC-07 | rating-service starts, rebuilds, logs and answers health on its own; touches only schema `rating` | IT + commands |

## Open decisions

| ID | Question | Status |
|---|---|---|
| OD-16 | Identify the match by `matchId` or `matchNo` | Decided 2026-11-30: `matchId`, learned from `/me` `feedbackDue` (design D-1) |

## Decision log

- 2026-11-30 — Design drafted ([design.md](design.md)) on branch `feature/match-feedback` (stacked on My game); AC-06 (`feedbackDue` in `/me`) and AC-07 (rating-service runs on its own) proposed; waiting for Gate 1.
- 2026-11-30 — Gate 1 (spec) approved by the owner ("duyệt hết như đề xuất"): whole design as recommended (D-1 `feedbackDue` with own `matchId` in `/me`; D-2 no "Not now"; D-3 `/me` works with `feedbackDue: null` when rating is down; D-4 non-participant 404; D-5 `fit VARCHAR(11)`; D-6 new `rating-service` in Compose; D-7 copy table). Status `APPROVED`.
- 2026-11-30 — Plan and test cases written ([implement.md](implement.md): T01–T07, TC-01…TC-24); waiting for Gate 2.
- 2026-11-30 — Gate 2 (plan) approved by the owner ("duyệt hết như đề xuất"): tasks T01–T07 and test cases TC-01…TC-24 as written, including agent-derived TC-07; build, full-flow test, review, then commit and push as for My game. Status `IN_PROGRESS`.
- 2026-11-30 — Build loop finished: rating-service + playmatch + gateway + frontend built; two review rounds (77 → 89/100; remaining lows fixed after round 2), scope and privacy reviews no open high; `scripts/precommit.sh` PIPELINE OK (app containers stopped, see review finding 1); full-flow script E2E OK 24/24. AC-01…AC-04, AC-06, AC-07 PASS; AC-05 NOT VERIFIED (owner browser check TC-22). Committed and pushed on the owner's request. Status `IN_REVIEW`.
- 2026-11-30 — Owner approved the review decisions ("duyệt hết như đề xuất"): test-run Hikari pool 3 in `compose.yaml` `backend-test` (option b); `privacy-auth.md` `/me` row allows own `feedbackDue`. Pipeline PASS with the whole stack running.
- 2026-12-01 — Owner merged the pull requests #10–#15 into `main`. Browser checks run by Claude on the owner's request ("làm cho tôi luôn"): headless Chrome over the DevTools protocol on Windows against the WSL stack (scratch scripts, not in the repo); results in implement.md "Acceptance evidence". Status stays `IN_REVIEW` until the owner confirms `DONE`.
- 2026-12-01 — Gate 3: owner merged the pull request and confirmed `DONE` ("đã merge PR, xác nhận DONE cả 6 feature"). Status `DONE`.
