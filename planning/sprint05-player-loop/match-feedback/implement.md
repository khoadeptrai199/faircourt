# F13 implementation — Match-fit feedback

Design: [design.md](design.md) (`APPROVED` 2026-11-30)

Branch: `feature/match-feedback`, cut from `feature/my-match-assignment` at `1a8b313` (My game not merged yet; review base = `feature/my-match-assignment`).

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-07 | **rating-service skeleton.** `backend/services/rating-service/` copied from the player-service shape: `pom.xml` (same dependencies as player-service, no new library), `RatingServiceApplication`, `application.yaml` (schema `rating`, DB block per conventions, `faircourt.playmatch.url` from `PLAYMATCH_URL`), `security/SecurityConfig` (only the two approved internal routes open, each for its own method; health public; everything else 401 JSON; no session, no CSRF — same as other services), `db/migration/V1__match_feedback.sql` (design §4, `VARCHAR(11)`, no FK). Parent `backend/pom.xml` module line; `backend/Dockerfile` `COPY services/rating-service/pom.xml` line; `compose.yaml` service `rating-service` (`*db-service`, `MODULE: rating-service`, `PLAYMATCH_URL`, no `ports:`) and gateway `RATING_URL: ${RATING_URL:-http://rating-service:8080}`; Compose comment line 5 lists the new service. Tests: `SchemaBoundaryTest`, `RatingSchemaIT`, `RatingServiceAccessIT`. | `DONE` |
| T02 | AC-01, AC-02, AC-06 | **playmatch-service.** New internal route `GET /internal/v1/games/{gameId}/matches/{matchId}/participant?userId=\|attendanceId=` (`match/MatchParticipantController`, `match/MatchParticipantQuery`; member → player id via the existing `PlayerClient.findMember`) answering `{attendanceId, matchState}` or 404. `MyAttendanceQuery` SQL adds `attendanceId` and `lastFinishedMatch` (design §4 rule) to the existing internal `my-attendance` answer. `SecurityConfig` opens the new route for GET only. Tests: `MatchParticipantIT` (new), `MyAssignmentIT` (new cases for `lastFinishedMatch`), `PlaymatchServiceAccessIT` rows, `MemberAttendanceIT` allowlist gains `attendanceId`, `lastFinishedMatch` (the approved new keys; only change to existing assertions). | `DONE` |
| T03 | AC-01…AC-04 | **rating-service feedback.** `feedback/FeedbackController` (`POST /internal/v1/games/{gameId}/feedback`, `GET /internal/v1/feedback/answered`), `feedback/FeedbackService` (`@Transactional` insert after the participant check; `matchState != FINISHED` → `409 STATE_CONFLICT`; primary-key violation → `409 STATE_CONFLICT`; `created_at` from injected `Clock`), `feedback/FeedbackFit`, `GiveFeedbackRequest`, `FeedbackResponse`, `FeedbackAnsweredResponse`, `playmatch/PlaymatchClient` (`RestClient`, 2 s connect / 5 s read, 404 → `NOT_FOUND`, other failure → `SERVICE_UNAVAILABLE`, no retry). Test `FeedbackIT` with a JDK `HttpServer` playmatch stub. | `DONE` |
| T04 | AC-01…AC-04, AC-06 | **gateway.** Route table entry `my-feedback` (`POST /api/v1/games/*/me/feedback`, local, `PLAYER`, CSRF on). Local controller method (identity exactly as `/me`: account wins, else guest cookie → auth-service; `gameId` parsed after the identity check; JSON only) → `RatingClient.give`. `/me`: from playmatch's `lastFinishedMatch` + `attendanceId`, ask `RatingClient.answered`; build `feedbackDue` or `null`; rating down or a bad rating answer → `feedbackDue: null`, rest of `/me` unchanged (D-3). `attendanceId` is never put in the browser answer. `StubService` gains rating stubs. Tests: `MyFeedbackIT` (new), `PlayerAccessIT` updates for the new `/me` key (exact bodies gain `"feedbackDue":null`; approved new key), `GatewayAccessMatrixIT` rows for the new route. | `DONE` |
| T05 | AC-05 | **frontend.** `api/types.ts` (`FeedbackFit`, `FeedbackDue`, `MyAttendance.feedbackDue`), `api/attendance.ts` `giveFeedback(gameId, matchId, fit)` through `client.ts` (CSRF), `copy/en.ts` the seven approved strings, `features/my-game/FeedbackCard.tsx` (three real buttons, ≥ 44 px, stacked on phones, a row from 768 px, disabled while saving, `useMutation`, exhaustive switch), `MyGamePage.tsx` shows it when `feedbackDue` is set and the card is the state card (not while in a match); success → thank-you line + `refresh()`; conflict → `refresh()`; error → `ErrorBanner` in the card. Pure helper `features/my-game/feedback.ts` (`FIT_OPTIONS` order + labels, `showFeedback(me)`) with Vitest `feedback.test.ts`. | `DONE` |
| T06 | all | **docs.** `API Document/backend.md` + `frontend.md` (new route, `/me` `feedbackDue`, internal routes, rating-service), `.claude/flow/maps/index.md` (rating-service row, migrations, tests, next free migration `rating V2`), `.claude/flow/maps/api-routes.md` (new route + internal routes), `planning/architecture/system-design.md` rating-service line "built in Match-fit feedback (2026-11-30)". Record rating-service RAM (`docker stats --no-stream`) in this file. | `DONE` |
| T07 | all | **validate + review.** `scripts/precommit.sh` (WSL); `docker compose up -d --build rating-service playmatch-service gateway`; full-flow script extended with feedback steps; one-service commands for rating-service (start, rebuild, logs, health); fresh-session `flow-reviewer`, `scope-guardian`, `privacy-reviewer`; fix rounds; `review.md`. TC-22 is the owner's browser check. | `DONE` |

## Test cases

Approved at Gate 2 together with the tasks. Oracle = where the expected value comes from.

| TC | Covers | Layer | Given | When | Then (status, body, rows, message) | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | IT (rating, `FeedbackIT`) | playmatch stub answers participant `{attendanceId: A, matchState: FINISHED}` | `POST /internal/v1/games/G/feedback` `{attendanceId: A, matchId: M, fit: ABOUT_RIGHT}` | `201`, body exactly `{"fit":"ABOUT_RIGHT"}`; one row `(M, A, ABOUT_RIGHT, created_at = clock)` | §13, §12 |
| TC-02 | AC-01 | IT (rating) | same, caller given as `userId: U` | POST with `userId` | stub received `userId=U` (not an attendance id); row stored with the attendance id the stub answered | §13 "verify this identity was in that finished match"; design §3.3 |
| TC-03 | AC-01 | IT (rating) | each of `TOO_EASY`, `ABOUT_RIGHT`, `TOO_HARD` | POST | `201`, stored value equals the sent value (`ABOUT_RIGHT` fits the column) | §4, design D-5 |
| TC-04 | AC-02 | IT (rating) | playmatch stub answers `404` | POST | `404 NOT_FOUND`, zero rows | design D-4 |
| TC-05 | AC-03 | IT (rating) | stub answers `matchState` `PLANNED`, then `ACTIVE`, then `CANCELLED` | POST | each `409 STATE_CONFLICT`, zero rows | §13 "finished match"; §5 |
| TC-06 | AC-03 | IT (rating) | one answer stored for (M, A) | POST again with another `fit` | `409 STATE_CONFLICT`; still one row with the first `fit` | §13 "one answer per player/match" |
| TC-07 | AC-03 | IT (rating) | none stored | two POSTs for (M, A) in parallel | exactly one `201` and one `409`; one row | §12 primary key — `agent-derived` (parallel case) |
| TC-08 | AC-04 | IT (rating) | — | `fit: "GOOD"`, `fit` missing, `matchId` missing / `"x"`, both or neither of `userId`/`attendanceId`, not JSON | `400 VALIDATION_FAILED`, stub not called, zero rows | §13 status codes |
| TC-09 | AC-02 | IT (rating) | playmatch stub down / answers 500 | POST | `503 SERVICE_UNAVAILABLE`, zero rows, no retry (stub got one call) | AD-15 |
| TC-10 | AC-02, AC-06 | IT (rating) | rows for (M, A) | `GET /internal/v1/feedback/answered?matchId=M&attendanceId=A` / other attendance / bad uuid | `{"answered":true}` / `{"answered":false}` / `400` | design §3.3 |
| TC-11 | AC-01, AC-02 | IT (playmatch, `MatchParticipantIT`) | finished match M in game G with guest A and member P (player stub knows P's user) | participant route by `attendanceId=A`; by `userId` of P | `200 {"attendanceId":A,"matchState":"FINISHED"}`; member gets own attendance id | design §3.3 |
| TC-12 | AC-02 | IT (playmatch) | M in game G; player Q in G not in M; M2 in game G2 | participant route for Q on M; A on M via game G2; unknown match; unknown user | each `404`, no state in body | design D-4, privacy-auth.md |
| TC-13 | AC-06 | IT (playmatch, `MyAssignmentIT`) | player finished match 1, then (a) nothing more, (b) now in planned match 2, (c) match 2 cancelled after match 1 finished, (d) never played | read `my-attendance` | (a) `lastFinishedMatch` = match 1 `{matchId, matchNo, courtNo}`; (b) `null`; (c) `null` (latest released is cancelled); (d) `null`; `attendanceId` = own id in all | design §3.2 rule |
| TC-14 | AC-07 | unit (`SchemaBoundaryTest`, rating) | rating sources and migrations | scan | no other service's schema mentioned | conventions (schema boundary test) |
| TC-15 | AC-07 | IT (`RatingSchemaIT`) | migrated `rating` schema | inspect | table `match_feedback` with PK `(match_id, attendance_id)`, check rejects `'GOOD'`, accepts `'ABOUT_RIGHT'`; no FK; Flyway history in `rating` | design §4 |
| TC-16 | AC-07 | IT (`RatingServiceAccessIT`) | running rating-service | health; each internal route with its method; wrong method; unknown path | health `200`; routes open only for their method; others `401` JSON | conventions (access matrix per service) |
| TC-17 | AC-01 | IT (gateway, `MyFeedbackIT`) | signed-in member; rating stub answers `201 {"fit":"TOO_HARD"}` | `POST /api/v1/games/G/me/feedback` with CSRF `{matchId, fit}` | `201`, `no-store`, body exactly `{"fit":"TOO_HARD"}`; stub got `userId` of the session, the body's `matchId`/`fit`, no cookie; a `userId`/`attendanceId` in the browser body is ignored | §13; privacy-auth.md identity |
| TC-18 | AC-02, AC-04 | IT (gateway) | — | no credential; stale guest cookie; no CSRF token; malformed game id; GET instead of POST | `401 UNAUTHENTICATED`; `401 GUEST_ACCESS_EXPIRED`; `403 CSRF_TOKEN_INVALID`; `404`; `405`/route rule as other routes — nothing forwarded to rating | §13, AD-06 |
| TC-19 | AC-02, AC-03 | IT (gateway) | rating stub answers `404`, `409`, `400`, down | POST | same status and code passed through; down → `503` | AD-15 |
| TC-20 | AC-06 | IT (gateway) | playmatch stub `lastFinishedMatch` set + `attendanceId`; rating stub `answered` false / true / down | `GET /me` | `feedbackDue` `{matchId, matchNo, courtNo}` / `null` / `null` with the rest of `/me` intact; body never contains `attendanceId`; `JsonAllowlist` (My game keys + `feedbackDue.*`) | design §3.2, D-3 |
| TC-21 | AC-02 | IT (`GatewayAccessMatrixIT`) | new route row | anonymous / account / guest | anonymous `401`; account and guest reach the controller | AD-09 |
| TC-22 | AC-05 | visual (owner, running stack) | guest page open; host finishes the guest's match | wait ≤ 15 s; tap "About right" | card "How was the match? / Match n · Court c / Only you see this answer." with three buttons appears; after the tap: "Thanks, noted.", card gone after the next read, buttons disabled while saving | §6, design §7 — human check |
| TC-23 | AC-05 | unit (Vitest, `feedback.test.ts`) | `/me` answers | `showFeedback(me)`; `FIT_OPTIONS` | shown only when `feedbackDue` set and no `assignment`; options in order Too easy, About right, Too hard with values `TOO_EASY`, `ABOUT_RIGHT`, `TOO_HARD` | §4, design §7 |
| TC-24 | AC-01…AC-06 | full flow (running stack, script) | host + 4 members + 1 guest, one match confirmed, started, finished | each player reads `/me`, answers once, answers again; the waiting fifth player tries the match id | `feedbackDue` for the four, `null` for the fifth; first answer `201`, second `409`; fifth `404`; `/me` after answer `feedbackDue: null`; one row per player in `rating.match_feedback` | §0 step 5 style, §17 step 4 |

No questions for the owner: expected values come from the blueprint or the approved design, except TC-07's parallel case (marked `agent-derived`).

## Files

| File | Added / changed | Why |
|---|---|---|
| `backend/services/rating-service/pom.xml` | added | T01 |
| `backend/services/rating-service/src/main/java/com/faircourt/rating/RatingServiceApplication.java` | added | T01 |
| `backend/services/rating-service/src/main/java/com/faircourt/rating/security/SecurityConfig.java` | added | T01 |
| `backend/services/rating-service/src/main/resources/application.yaml` | added | T01 |
| `backend/services/rating-service/src/main/resources/db/migration/V1__match_feedback.sql` | added | T01 |
| `backend/services/rating-service/src/main/java/com/faircourt/rating/feedback/*.java` (controller, service, `FeedbackFit`, request/response records) | added | T03 |
| `backend/services/rating-service/src/main/java/com/faircourt/rating/playmatch/PlaymatchClient.java` | added | T03 |
| `backend/services/rating-service/src/test/java/com/faircourt/rating/{SchemaBoundaryTest,RatingSchemaIT,RatingServiceAccessIT,FeedbackIT}.java` | added | T01, T03 |
| `backend/pom.xml`, `backend/Dockerfile`, `compose.yaml` | changed | T01 |
| playmatch `match/MatchParticipantController.java`, `match/MatchParticipantQuery.java` | added | T02 |
| playmatch `attendance/MyAttendanceQuery.java`, `MyAttendanceResponse.java`, `MemberAttendanceService.java`, `security/SecurityConfig.java` | changed | T02 |
| playmatch tests `MatchParticipantIT.java` (added), `MyAssignmentIT.java`, `PlaymatchServiceAccessIT.java`, `MemberAttendanceIT.java` (changed) | | T02 |
| gateway `routing/GatewayRouteTable.java`, `player/PlayerAccessController.java`, `player/MyAttendanceResponse.java`, `guest/PlaymatchClient.java`, `application.yaml` (rating url) | changed | T04 |
| gateway `player/RatingClient.java`, `player/FeedbackDue.java`, `player/GiveFeedbackRequest.java`, `player/FeedbackResponse.java` | added | T04 |
| gateway tests `MyFeedbackIT.java` (added), `PlayerAccessIT.java`, `StubService.java`, `GatewayAccessMatrixIT.java` (changed) | | T04 |
| `frontend/src/api/types.ts`, `api/attendance.ts`, `copy/en.ts`, `features/my-game/MyGamePage.tsx` | changed | T05 |
| `frontend/src/features/my-game/FeedbackCard.tsx`, `feedback.ts`, `feedback.test.ts` | added | T05 |
| `API Document/backend.md`, `API Document/frontend.md`, `.claude/flow/maps/index.md`, `.claude/flow/maps/api-routes.md`, `planning/architecture/system-design.md` | changed | T06 |
| `planning/sprint05-player-loop/match-feedback/review.md` | added | T07 |

| Internal-structure files added during build (CLAUDE.md hard rule 2: recorded here) | added | rating `common/ClockConfig.java` (injected `Clock`), rating `playmatch/MatchState.java` (enum of the participant answer), playmatch `attendance/LastFinishedMatch.java` and `match/MatchParticipantResponse.java` (records), playmatch `match/MatchParticipantService.java` (member/guest lookup, keeps the controller thin), gateway `player/FeedbackFit.java` (enum); tests rating `PlaymatchDownIT.java`, gateway `FeedbackRatingDownIT.java` (closed-port cases); changed gateway `GuestTestBase.java` (rating url points at the stub) and frontend `myCard.test.ts` (literals gain `feedbackDue: null`) |

Deleted files: none. No new library (rating-service uses the same Spring Boot starters as player-service), no new environment variable in `.env.example` (Compose defaults), no published port.


## Commands executed

Only commands that were actually run, with their real result. Machine: Windows PC, Docker in WSL (Ubuntu 24.04).

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-11-30 | Windows (Git Bash) | `git switch -c feature/match-feedback` (from `feature/my-match-assignment` at `1a8b313`) | PASS |
| 2026-11-30 | WSL (implementer A) | `docker compose run --rm --build backend-format` | PASS |
| 2026-11-30 | WSL (implementer A) | `docker compose --profile test run --rm --build backend-test mvn -B -pl services/rating-service,services/playmatch-service -am verify` | PASS (playmatch 179 incl. 21 unit, rating 19) |
| 2026-11-30 | WSL (implementer A) | `docker compose build rating-service` | PASS |
| 2026-11-30 | WSL (implementer B) | `docker compose --profile test run --rm --build backend-test mvn -B -pl services/gateway -am verify` | PASS (gateway 130) |
| 2026-11-30 | WSL (implementer B) | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` | first run FAIL (`giveFeedback` missing in `api/attendance.ts`, tsc), rerun PASS (Vitest 23) |
| 2026-11-30 | WSL | `bash scripts/precommit.sh` | PASS (`PIPELINE OK`, all 8 modules incl. rating-service) |
| 2026-11-30 | WSL | `docker compose up -d --build rating-service playmatch-service gateway` | PASS, all healthy; rating-service has no host port; `docker stats` rating-service 334 MiB |
| 2026-11-30 | WSL | full-flow script (local scratch file, not in the repo; steps below) | runs 1 and 3 FAIL (WSL localhost answered `000` for the first seconds; wait loop added to the script); run 2 FAIL in the script's own expectations (old exact `/me` bodies without the new `feedbackDue` key; an anonymous POST without a CSRF token gets 403 from the CSRF check first, as on every write route) — script fixed; run 4 `E2E OK` (24/24) |
| 2026-11-30 | WSL | `docker compose stop rating-service` → `docker compose up -d --build rating-service` → `docker compose logs --tail 3 rating-service` | PASS: stopped (exited), rebuilt and healthy, logs readable (AC-07 one-service commands) |
| 2026-11-30 | WSL (fix round 1) | `backend-format`; frontend format/test/build; `mvn -B -pl services/gateway,services/rating-service,services/playmatch-service -am verify` | format PASS; frontend PASS; verify FAIL with the dev stack running (`PlaymatchSchemaIT`: Postgres "too many clients"), PASS with `-e SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=3` (gateway 133, playmatch 180, rating 21 + new IT) |
| 2026-11-30 | WSL | `docker compose stop gateway auth-service player-service playmatch-service rating-service` + `bash scripts/precommit.sh` | PASS (`PIPELINE OK`, all 8 modules) |
| 2026-11-30 | WSL | `docker compose up -d --build gateway auth-service player-service playmatch-service rating-service` + full-flow script | all healthy; `E2E OK` (24/24); rating-service 313 MiB |
| 2026-11-30 | WSL | after review round 2 fixes (gateway `FeedbackFit` end to end + unknown-answer test, rating `FeedbackQuery`, frontend duplicate assertion): app containers stopped + `bash scripts/precommit.sh`; stack rebuilt; full-flow script twice | `PIPELINE OK` (8 modules; `MyFeedbackIT` 13, `FeedbackIT` 11); all healthy; `E2E OK` (24/24) both runs |
| 2026-11-30 | WSL | after the owner's decisions (test pool 3 in `compose.yaml` `backend-test`, privacy rule row): `bash scripts/precommit.sh` with the whole dev stack running | `PIPELINE OK` (8 modules), no "too many clients"; 49 Postgres connections in use afterwards |

Full-flow script steps (gateway `http://localhost:9090`, seeded demo accounts): host creates a doubles game with 2 courts; player1–4 join; a guest checks in and is approved; host confirms one suggested court, starts and finishes it → the four players' `/me` carry `feedbackDue` = `{matchId, matchNo, courtNo}` of that match, the waiting fifth `null`, no `attendanceId` in any `/me` → each of the four answers `ABOUT_RIGHT` (`201 {"fit":"ABOUT_RIGHT"}`) → a second answer is `409 STATE_CONFLICT` → the fifth player posting that match id gets `404` → bad fit `400` → anonymous with a CSRF token `401`, without one `403` → `feedbackDue` is `null` for all four after answering → `rating.match_feedback` has 4 rows, all `ABOUT_RIGHT` → a second match is confirmed and cancelled: nobody gets a prompt → the frontend serves the three new strings.

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01…TC-03, TC-11, TC-17, TC-24 | `PASS` | `FeedbackIT`, `MatchParticipantIT`, `MyFeedbackIT` in precommit 2026-11-30; full flow "first answer 201 for each player", 4 rows in `rating.match_feedback` |
| AC-02 | TC-04, TC-09, TC-12, TC-18, TC-19, TC-21, TC-24 | `PASS` | precommit; full flow "fifth player 404", "anonymous with CSRF token 401" |
| AC-03 | TC-05…TC-07, TC-24 | `PASS` | precommit (`FeedbackIT` 409 cases with row counts, parallel case); full flow "second answer 409 STATE_CONFLICT" |
| AC-04 | TC-08, TC-18 | `PASS` | precommit; full flow "bad fit 400" |
| AC-05 | TC-23 (Vitest) `PASS`; TC-22 browser check | `PASS` | 2026-12-01, headless Chrome (DevTools protocol, Windows) against the WSL stack, scratch scripts not in the repo: the feedback card appeared after finish without reload; clicking "About right" showed "Thanks, noted."; a second answer got 409; no sideways scroll at 320 / 375 / 768 / 1280 px |
| AC-06 | TC-10, TC-13, TC-20, TC-24 | `PASS` | precommit (`MyAssignmentIT`, `MyFeedbackIT`, `FeedbackRatingDownIT`); full flow feedbackDue 4/1, `null` after the answer, `null` after a cancelled match |
| AC-07 | TC-14…TC-16, one-service commands, RAM | `PASS` | `SchemaBoundaryTest`, `RatingSchemaIT`, `RatingServiceAccessIT`; stop / rebuild / start / logs on its own; healthy; 313–334 MiB |

## Deviations from the design

- **Request order in the gateway (fixed in review round 1):** the identity is checked before the body is read, so a caller with no credential gets 401 even with a broken body; a non-JSON content type is 400, not 415.
- **Frontend type:** `feedbackDue` is a required `FeedbackDue | null` (the backend always sends the key); type `Feedback` mirrors the backend `FeedbackResponse`.
- **Gateway** reuses its `FeedbackDue` record for playmatch's `lastFinishedMatch` (same three keys); a malformed `lastFinishedMatch` or any rating failure on `/me` gives `feedbackDue: null` (D-3), not 503.
- **rating `FeedbackService`** uses `TransactionTemplate` around a single `INSERT … ON CONFLICT (match_id, attendance_id) DO NOTHING` (0 rows → `409 STATE_CONFLICT`) instead of an `@Transactional` method that catches the key violation: the playmatch call must stay outside the transaction (design §4). Same pattern as `MemberAttendanceService` and `GuestCheckInService`.
- **playmatch `lastFinishedMatch`** uses `LEFT JOIN LATERAL … ORDER BY released_at DESC, match_no DESC` in the same single statement (the `match_no` tie-break matters only with a fixed test clock).
- **Existing test changed beyond key additions:** `MyAssignmentIT.afterFinishOrCancelThePlayersAreReadyWithNoAssignment` — the four players of the finished match now expect `lastFinishedMatch` (the new approved rule); the cancelled-match players still expect `null`.
- **Signed-in GET/PUT/PATCH/DELETE** on the feedback route answer `403` (measured; route rule + CSRF), pinned in `MyFeedbackIT`.
- **Running the ITs with the whole dev stack up** exhausted Postgres connections (five services hold pools); owner chose a pool of 3 per test context (`backend-test` env in `compose.yaml`, 2026-11-30), pipeline green with the stack running.
- **"Thanks, noted."** stays visible only until the next `/me` read removes the card (as design §7 / TC-22 say); the owner judges it at the browser check.
