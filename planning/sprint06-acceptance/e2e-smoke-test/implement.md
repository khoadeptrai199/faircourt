# F15 implementation — End-to-end smoke test + acceptance check

Design: [design.md](design.md) (`APPROVED` 2026-11-30)

Branch: `feature/e2e-smoke-test`, cut from `feature/host-assessment` at `16fc406` (review base = `feature/host-assessment`).

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-04 | **Module skeleton.** `backend/tests/e2e-smoke/pom.xml` (artifact `e2e-smoke`, packaging jar, no main code; test dependencies JUnit Jupiter, AssertJ, Jackson, `common-web` test-jar — all already managed in the parent; failsafe `skipITs=true` by default, `false` in profile `e2e`; test classes named `*E2E` included by failsafe only in that profile). Parent `backend/pom.xml`: module `tests/e2e-smoke` + profile `e2e`. `backend/Dockerfile`: `COPY tests/e2e-smoke/pom.xml tests/e2e-smoke/` in the dependency layer. `compose.yaml` `backend-test`: `DEMO_PASSWORD: ${DEMO_PASSWORD}`, `DEMO_HOST_EMAIL: ${DEMO_HOST_EMAIL}`, `E2E_BASE_URL: ${E2E_BASE_URL:-http://gateway:8080}`. | `DONE` |
| T02 | AC-01 | **Helper `Browser`.** One `HttpClient` with its own `CookieManager` per simulated browser; `csrf()` (GET `/api/v1/auth/csrf`, keeps the token), `get/post/patch(path, json)` sending the CSRF header on writes, `login(email)`, JSON parsing with Jackson; never logs bodies, cookies or passwords. Waits up to 60 s for `GET /actuator/health` = UP before the first step. | `DONE` |
| T03 | AC-01 | **`HostGuestFlowE2E`** with ordered steps (design §5): step 1 public sample page + allowlist; step 2 host creates a 2-court doubles game, 8 members join, board 8 READY, guest check-in PENDING; step 3 approve, suggest, swap the guest in if needed, confirm court 1, guest `/me` own assignment only; step 4 start, finish, guest READY + `feedbackDue`, feedback 201 then 409, suggestions again 200, no attendance in two unreleased matches; step 5 anonymous 401s, other member 404 on `/me` and 403 on host reads/writes, stale confirm 409 `MATCH_CONFLICT` with the board unchanged; extra host assessment of the guest → board shows it, public + guest `/me` without level. Sample public code read from `GET /api/v1/host/games` of the host (the seeded game is the host's) — no DB access. | `DONE` |
| T04 | AC-01, AC-04 | **Run.** `scripts/precommit.sh` (proves the module is skipped by default and the rest stays green); stack up; the smoke command (design §6) → PASS; run it twice to show it is repeatable. | `DONE` |
| T05 | AC-02, AC-03 | **`/acceptance-check`.** Steps 1–6 (step 6: tell the owner, `docker compose down` then `docker compose up -d`, no `-v`; then board of the test game still shows the finished match, host and guest pages load, the guest jar's `/me` still answers — run with a small saved-cookie variant of the smoke helper or curl jar) and the §17 checklist line by line with evidence; 375 px / desktop and the two-minute demo marked for the owner. | `DONE` |
| T06 | all | **Docs.** `implement.md` evidence; the run command in this file and in `.claude/flow/maps/index.md` (new module); `planning/sprint06-acceptance/SPRINT.md` gate evidence rows. | `DONE` |
| T07 | all | **Review.** Fresh-session `flow-reviewer`, `scope-guardian`, `privacy-reviewer`; fix rounds; `review.md`; commit and push. | `DONE` |

## Test cases

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | E2E | stack up, seeded sample game | anonymous reads the sample public page | 200; 2 courts; title, venue, times present; `JsonAllowlist` public keys only | §0 step 1, §17 line 1 |
| TC-02 | AC-01 | E2E | host jar | login, create game (2 courts, doubles), 8 members join, board | 8 players `READY` | §0 step 2 |
| TC-03 | AC-01 | E2E | guest jar | CSRF + check-in; `/me` | 201 `PENDING`, message "Waiting for host approval"; `/me` `PENDING`, `assignment` null | §0 step 2, §13 example |
| TC-04 | AC-01 | E2E | TC-02/03 | approve guest; suggestions; swap guest in if absent; confirm | 201 `PLANNED`, court 1; board shows the four; guest `/me` = own `matchNo`, `courtNo` 1, `PLANNED`, keys ⊆ My game allowlist | §0 step 3 |
| TC-05 | AC-01 | E2E | TC-04 | start; guest `/me`; finish; guest `/me` | `PLAYING`/`ACTIVE`; then `READY`, `assignment` null, `feedbackDue` = that match | §0 step 4, §11 |
| TC-06 | AC-01 | E2E | TC-05 | guest feedback ABOUT_RIGHT twice | 201 `{"fit":"ABOUT_RIGHT"}`, then 409 `STATE_CONFLICT` | §13 feedback |
| TC-07 | AC-01 | E2E | TC-05 | host suggestions again; board | 200 with a proposal; no attendance id in two unreleased matches | §0 step 4 |
| TC-08 | AC-01 | E2E | anonymous jar | guest's `/me` (no cookie), host board, approve, confirm, start | 401 each | §0 step 5 |
| TC-09 | AC-01 | E2E | another signed-in player: player1, a member of the test game who is not its host | player1 reads host board, approves, confirms, starts, assesses; reads `/me` | 403 on every host route; `/me` shows only player1's own state, never the guest's | §0 step 5 "a different signed-in player" |
| TC-10 | AC-01 | E2E | a planned match on court 1 | host confirms another lineup that reuses one of its players on court 2 | 409 `MATCH_CONFLICT`; board before = board after (players, courts, matches) | §0 step 5, §17 |
| TC-11 | AC-01 | E2E | guest READY | host assesses the guest (level 3, OBSERVED) | 201; board shows 3/OBSERVED; public page and guest `/me` contain no band, status or note | Host skill assessment design |
| TC-12 | AC-01 | E2E | — | run the smoke command twice | both PASS (fresh game each run) | design D-1 |
| TC-13 | AC-04 | pipeline | — | `scripts/precommit.sh` | PASS; log shows the e2e module with no integration tests executed | design D-3 |
| TC-14 | AC-02 | acceptance | finished match in the test game | `docker compose down` → `docker compose up -d` (no `-v`) | after healthy: host board of the test game shows the finished match; host and guest pages (`/`, `/g/{code}`, `/my/games/{id}`) answer 200; the saved guest cookie still gets 200 on `/me` | §0 step 6 |
| TC-15 | AC-03 | acceptance | — | `/acceptance-check checklist` | each of the nine §17 lines PASS / FAIL / NOT VERIFIED with evidence | §17 |
| TC-16 | AC-03 | owner | — | 375 px phone and desktop views; two-minute demo | owner's judgement | §0, §17 lines 8–9 |

TC-09 note: all eight seeded members join the test game (step 2 needs eight Ready players), so the "different signed-in player" is a member of the game who is not its host (player1). That matches §0 step 5 ("a different signed-in player's request cannot read the guest's assignment or call host write routes"). `agent-derived` choice — challenge if you want an account outside the game instead (none is seeded).

## Files

| File | Added / changed | Why |
|---|---|---|
| `backend/tests/e2e-smoke/pom.xml` | added | T01 |
| `backend/tests/e2e-smoke/src/test/java/com/faircourt/e2e/Browser.java` | added | T02 |
| `backend/tests/e2e-smoke/src/test/java/com/faircourt/e2e/HostGuestFlowE2E.java` | added | T03 |
| `backend/pom.xml`, `backend/Dockerfile`, `compose.yaml` | changed | T01 |
| `.claude/flow/maps/index.md`, `planning/sprint06-acceptance/SPRINT.md` | changed | T06 |
| `planning/sprint06-acceptance/e2e-smoke-test/review.md` | added | T07 |

Deleted files: none. No new library, no migration, no new `.env` variable (`DEMO_PASSWORD`, `DEMO_HOST_EMAIL` exist), no published port.

## Commands executed

Only commands that were actually run, with their real result. Machine: Windows PC, Docker in WSL (Ubuntu 24.04).

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-11-30 | Windows (Git Bash) | `git switch -c feature/e2e-smoke-test` (from `feature/host-assessment` at `16fc406`) | PASS |
| 2026-11-30 | WSL (implementer) | `docker compose run --rm --build backend-format` | PASS (twice) |
| 2026-11-30 | WSL (implementer) | `bash scripts/precommit.sh` (stack running) | PASS (`PIPELINE OK`); module `e2e-smoke` SUCCESS with failsafe "Tests are skipped." (TC-13); run again after the pom change: PASS |
| 2026-11-30 | WSL (implementer) | `docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify` | earlier attempts: one compile error (cast to `ObjectNode`), one run that skipped the tests (profile placement, see Deviations); then run 1 PASS — `HostGuestFlowE2E` 11 tests, 0 failures (5.3 s); run 2 PASS — 11/11 (2.0 s), fresh game each run (TC-12) |
| 2026-11-30 | WSL | §0 step 6 script (scratch file, not in the repo): build a game with a finished match and a guest cookie jar → `docker compose down` → `docker compose up -d` (no `-v`) → wait until all healthy → check | first run: setup FAIL in the script (cookie jars on the Windows drive), restart itself PASS (all healthy); second run PASS: board before `Step 6, 4 players, matchesPlayed [1,1,1,1]`; after restart the match row is `FINISHED`, the guest's saved cookie gets `200` on `/me` (same `feedbackDue`), app routes `/`, `/g/{code}`, `/my/games/{id}`, `/host/games/{id}` answer 200 (the page shell; rendering not checked in a browser), page APIs answer 200 (public API, guest `/me`, host board after a new login); the host's login session did not survive (see AC-02); after a new host login the board shows the same 4 players with `matchesPlayed [1,1,1,1]` |
| 2026-11-30 | WSL (fix round 1) | `backend-format`; smoke command; `bash scripts/precommit.sh` | PASS; `HostGuestFlowE2E` 12/12 (new guest-cookie test); `PIPELINE OK` |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01…TC-12 | `PASS` | `HostGuestFlowE2E` 11/11 twice, then 12/12 after the review fix round (2026-11-30) |
| AC-02 | TC-14 | `PASS` (with a limitation) | game, finished match and guest cookie survive `down`/`up -d` without `-v`; app routes and page APIs answer 200 (rendering not checked in a browser; the step-6 script is a scratch file, not committed). **Limitation:** account login sessions live in the gateway's memory, so the host (and any member) must log in again after a restart. §0 step 6 asks only that the session (= game) and finished match remain, pages load and the guest cookie stays valid — all met |
| AC-03 | TC-15, TC-16 | `PASS` for 8 of 9 lines; line 9 (two-minute demo) `NOT VERIFIED` (owner) | §17 table below |
| AC-04 | TC-13 | `PASS` | `scripts/precommit.sh` log: `e2e-smoke` "Tests are skipped." |

### §17 scope acceptance checklist (2026-11-30)

| # | Line | Result | Evidence |
|---|---|---|---|
| 1 | Anonymous public response contains no attendance names, bands, match IDs or guest credentials | `PASS` | `HostGuestFlowE2E` step 1 and the assessment step (`JsonAllowlist` on the public page); `PublicGameIT` |
| 2 | Host can create a session, approve a guest and see the full board; another account gets 403 on host routes | `PASS` | E2E steps 2–3 (create, approve, board) and step 5 (player1: 403 on board, approve, confirm, start, assess) |
| 3 | Member and guest can read their own assignment; neither can query another player's assignment or host board | `PASS` | E2E step 3 (guest own assignment, allowlist), step 5 (member own `/me` only, board 403); `MyAssignmentIT` (member and guest) |
| 4 | Suggestions do not persist; confirm persists exactly one four-player, two-team planned match | `PASS` | `MatchSuggestionsIT.theSeededGroupFormsTwoSimilarBalancedCourtsAndNothingIsSaved`, `MatchConfirmIT.confirmingFourReadyPlayersSavesOnePlannedMatchAndAssignsThemAndNothingElseChanges`; E2E step 3 |
| 5 | Court and player cannot be assigned twice while unfinished; finish/cancel releases both | `PASS` | E2E stale confirm 409 with the board unchanged; `MatchConfirmIT` 409 cases (player in a planned match, busy court); `MatchLifecycleIT` release on finish and cancel |
| 6 | Four players see match number and court number after confirm; public viewers do not | `PASS` | `MyAssignmentIT` (four see own, fifth none), My game full flow 2026-11-27; E2E guest `/me` + public allowlist |
| 7 | Second round accounts for time spent waiting; host can always override a suggestion | `PASS` | `MatchSuggesterTest.amongEqualMatchesPlayedTheLongerWaitingPlayersAreSelected`, `MatchLifecycleIT` (finish resets wait time); override: confirm accepts any lineup of ready players (`MatchConfirmIT`; the E2E swap branch runs only when the suggestion leaves the guest out — whether it ran in the two runs was not recorded) |
| 8 | Phone layout works at 320px+; loading, empty, permission, expired access and conflict states are readable | `PASS` | 2026-12-01, headless Chrome (DevTools protocol, Windows) against the WSL stack: all routes at 320–1280 px with no sideways scroll; loading, empty, 403, expired guest, 409 and outage states show readable text (evidence: Responsive + accessibility polish implement.md, AC-01 and AC-04) |
| 9 | The badminton presentation can demo guest join → host assignment → player view in about two minutes | `NOT VERIFIED` (owner accepted, 2026-12-01) | demo skipped by the owner; not run |

## Deviations from the design

- **Profile `e2e` lives in `backend/tests/e2e-smoke/pom.xml`**, not in the parent: the module's own `skipITs=true` overrode a property from a parent profile, so the tests were silently skipped. Parent pom only has the module line. Run command unchanged.
- **Second planned match** in the E2E is built from four Ready members (not the guest), so step 5 has a planned match to conflict with and the guest stays free; the stale confirm targets court 2 and reuses one of its players.
- **TC-09 "other signed-in player"** is a Ready member of the test game who is in no match (not player1 by name): same meaning as the plan (a member who is not the host).
- **Host login after restart** is required (gateway sessions are in memory) — recorded under AC-02, not a code change.
