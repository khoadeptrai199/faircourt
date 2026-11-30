# F13 review — Match-fit feedback

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `flow-reviewer` round 1 (fresh session) | 2026-11-30 | `git diff feature/my-match-assignment` + untracked files | BLOCKED, 77/100 — AI-agent behaviour gate failed (files outside the plan not recorded); medium: string-typed match state |
| `flow-reviewer` round 2 (fresh session) | 2026-11-30 | same, after fix round 1 | MINOR_REWORK, 89/100 — all override gates PASS (AI-agent gate conditional on recording the extra files, done); 1 medium (Postgres connections), 5 low |
| `scope-guardian` | 2026-11-30 | same (before fix round 1) | only low findings; no scope breach, no unapproved route, dependency, port or copy |
| `privacy-reviewer` | 2026-11-30 | same (before fix round 1) | no issues found; 2 low + 1 accepted design risk |
| Owner | — | — | browser check TC-22 pending; two decisions pending (findings 1 and 2) |

Review-round limit (2) reached; the low findings of round 2 were fixed directly after it and checked by the pipeline and the full-flow script, not by a third review.

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | medium | `compose.yaml` (five database services) / `scripts/precommit.sh` | With the whole dev stack running, the integration tests exhaust Postgres `max_connections` (100; the running services hold about 40): `PlaymatchSchemaIT` fails with "too many clients". The pipeline is green only with the app containers stopped (postgres stays up) | Pipeline run with `docker compose stop gateway auth-service player-service playmatch-service rating-service` first. Config change needs the owner: (a) keep stopping the app containers before the pipeline, add the step to `scripts/precommit.sh`; (b) smaller Hikari pool for the test run (`backend-test` service env); (c) higher Postgres `max_connections` in `compose.yaml` | `OPEN` (owner decision) |
| 2 | low | `.claude/rules/privacy-auth.md` DTO table | The `/me` row still lists only state, `matchNo`, `courtNo`, `matchState`; `/me` now also has `feedbackDue {matchId, matchNo, courtNo}` (owner-approved D-1) | Proposed text: add "own `feedbackDue {matchId, matchNo, courtNo}` (own last finished, unanswered match)" to "May contain". Rule file → needs owner OK | `OPEN` (owner decision) |
| 3 | medium (gate) | `implement.md` | Files outside the plan not recorded; deviations "none" | Extra internal-structure files and all deviations recorded | `FIXED` |
| 4 | medium | rating `PlaymatchClient` / `FeedbackService`, playmatch `MyAttendanceQuery` | Match state compared as a string literal | rating `playmatch/MatchState` enum (unknown → 503); playmatch maps to `MatchState` | `FIXED` |
| 5 | low | gateway `PlayerAccessController.giveFeedback` | Body parsed before the identity check: no credential + bad body gave 400/415 instead of 401 | Raw body read after `resolveCaller`; non-JSON → 400; tests for anonymous and stale cookie + bad body → 401 | `FIXED` |
| 6 | low | gateway fit | Fit as `String` + hard-coded set; rating's answer passed through unchecked | `FeedbackFit` enum end to end (`FeedbackResponse(FeedbackFit)`, `RatingClient.give`); unknown answer from rating → 503 (test added) | `FIXED` |
| 7 | low | rating `PlaymatchClient` | Unreadable 200 body → 500 | Catch `RestClientException` → 503; tests for unreadable body, unknown state, closed port | `FIXED` |
| 8 | low | playmatch `MatchParticipantController` | Controller did the member/guest lookup | `MatchParticipantService` | `FIXED` |
| 9 | low | rating `FeedbackService.answered` | Read SQL in the command service | `FeedbackQuery` | `FIXED` |
| 10 | low | tests | Down cases only via 500; weak status assertions; no guest `/me` allowlist; no player-down test | Closed-port tests (`PlaymatchDownIT`, `FeedbackRatingDownIT`), pinned statuses, guest allowlist + no `attendanceId`, player-down 503 | `FIXED` |
| 11 | low | frontend | `feedbackDue?` optional; type name; duplicate assertion | Required `FeedbackDue \| null`; type `Feedback`; duplicate removed | `FIXED` |
| 12 | low | `.claude/flow/maps/index.md` | New test classes missing | Added | `FIXED` |
| 13 | low | `FeedbackService` uses `TransactionTemplate` + `ON CONFLICT DO NOTHING` | Differs from plan wording | Recorded under Deviations (playmatch call must stay outside the transaction) | `ACCEPTED (deviation listed)` |
| 14 | low | `FeedbackCard` "Thanks, noted." | Visible only until the next `/me` read removes the card | As designed (§7, TC-22); owner judges at the browser check | `OPEN` (owner, TC-22) |
| 15 | low (accepted risk) | internal routes of rating and playmatch | Trust the caller ids in body/query; protected by the private network only | Same pattern as `my-attendance`; existing backlog item "move internal routes to the identity token"; listed for the pre-deployment gate | `ACCEPTED (backlog)` |

## Acceptance trace

| AC | Implementation | Test / check | Verdict |
|---|---|---|---|
| AC-01 | gateway route → rating `FeedbackService` (participant check in playmatch, one insert) | `FeedbackIT`, `MatchParticipantIT`, `MyFeedbackIT`; full flow 4 × 201, 4 rows | `PASS` |
| AC-02 | identity from session/cookie; participant query on game + match + caller; 404 | `MatchParticipantIT`, `MyFeedbackIT`, `GatewayAccessMatrixIT`; full flow fifth player 404, anonymous 401 | `PASS` |
| AC-03 | `FINISHED` only; primary key + `ON CONFLICT DO NOTHING` | `FeedbackIT` (PLANNED/ACTIVE/CANCELLED, second, parallel, row counts); full flow second answer 409 | `PASS` |
| AC-04 | gateway + rating validation | `MyFeedbackIT`, `FeedbackIT`; full flow bad fit 400 | `PASS` |
| AC-05 | `FeedbackCard`, `feedback.ts` | Vitest `feedback.test.ts`; browser TC-22 not run | `NOT VERIFIED` (owner) |
| AC-06 | playmatch `lastFinishedMatch`; gateway `feedbackDue` with degrade | `MyAssignmentIT`, `MyFeedbackIT`, `FeedbackRatingDownIT`; full flow | `PASS` |
| AC-07 | `rating-service` module, schema, Compose service | `SchemaBoundaryTest`, `RatingSchemaIT`, `RatingServiceAccessIT`; stop/rebuild/start/logs; 313–334 MiB | `PASS` |

## Gate

- Pre-commit pipeline: `PASS` (2026-11-30, Windows PC, WSL; app containers stopped first, see finding 1)
- `API Document` updated: yes (`README.md` stays empty by owner decision)
- Result: `PASSED` for the code (no open high finding; the open medium is an environment/config decision for the owner)
- Not verified: TC-22 browser check (card, three buttons, "Thanks, noted.")
