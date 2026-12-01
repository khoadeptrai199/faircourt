# F14 implementation — Host skill assessment

Design: [design.md](design.md) (`APPROVED` 2026-11-30)

Branch: `feature/host-assessment`, cut from `feature/match-feedback` at `7fd5e21` (review base = `feature/match-feedback`).

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-01, AC-03 | **player-service write.** Package `com.faircourt.player.assessment`: `HostAssessmentInternalController` (`POST /internal/v1/players/{playerId}/assessments`, JSON only), `SkillAssessmentService` (one `@Transactional` method: lock profile `FOR UPDATE` → unknown 404; insert `skill_assessment` (source `HOST`, `reviewer_user_id`, `game_id`, `answers` NULL, `band`, `note`, `created_at` from the injected `Clock`); update `player_profile.current_band`, `band_status`), `RecordHostAssessmentRequest`, `HostAssessmentResult` records, `BandStatus` enum (`OBSERVED`, `CONFIRMED` accepted). Validation again in player-service (band 1–4, status, note ≤ 300 after trim, control characters except `\n`/`\r` refused). `security/SecurityConfig` opens the route for POST only. Test `HostAssessmentIT` (new) + `PlayerServiceAccessIT` row. | `DONE` |
| T02 | AC-01…AC-05 | **playmatch-service host route.** Package `com.faircourt.playmatch.assessment`: `HostAssessmentController` (`POST /api/v1/host/games/{gameId}/assessments`, `CallerIdentity`), `AssessmentService` (`AccessPolicy.requireHost`; game `CLOSED` → 409; attendance not in game → 404; `LEFT` → 409; validate body; `PlayerClient.recordAssessment(playerId, gameId, hostUserId, band, status, note)`; no local write, no retry), `RecordAssessmentRequest`, `HostAssessmentResponse`, `BandStatus`. `guest/PlayerClient` gains `recordAssessment` (404 → `NOT_FOUND`, other failure / unreadable → `SERVICE_UNAVAILABLE`). `security/SecurityConfig`: identity token required like the other host routes. Test `HostAssessmentIT` (new, player-service as JDK `HttpServer` stub that records the call) + `PlaymatchServiceAccessIT` rows. | `DONE` |
| T03 | AC-02 | **gateway.** Route `host-assessments`: `POST /api/v1/host/games/*/assessments`, `HOST`, playmatch, audience playmatch. `GatewayAccessMatrixIT` rows. | `DONE` |
| T04 | AC-01, AC-04 | **cross-check reads.** playmatch `MatchSuggestionsIT` (or `HostAssessmentIT`): with the player stub answering the new level after an assessment, the snapshot passed to the matcher carries the new band (no matcher change). Privacy: `PublicGameIT` and `MyAssignmentIT`-style read after an assessment contain no band, status or note (existing allowlists, one added case). | `DONE` |
| T05 | AC-06 | **frontend.** `api/types.ts` (`RecordAssessment`, `HostAssessment`), `api/host.ts` `recordAssessment(gameId, body)` via `client.ts` (CSRF), `copy/en.ts` the 14 approved strings, `features/host-board/AssessPanel.tsx` (dialog/sheet: four level buttons as a radio group, two status buttons, optional note with counter, Save/Cancel; Save disabled until level + status chosen and while saving; focus into the panel, Escape/Cancel closes and focus returns to the row button; `useMutation` exhaustive switch; 409 → message + board reload), `features/host-board/assess.ts` (pure: `BAND_OPTIONS`, `canSave(form)`, `noteLength`), `assess.test.ts` (Vitest), `PlayerList.tsx` (a "Set level" button per row in states other than `LEFT`), `components/PlayerChip.tsx` ("Observed"/"Confirmed" tag), `HostBoardPage.tsx` (open/close panel, reload on success). | `DONE` |
| T06 | all | **docs.** `API Document/backend.md` + `frontend.md` (route row, internal route), `.claude/flow/maps/api-routes.md`, `.claude/flow/maps/index.md` (new packages and tests). | `DONE` |
| T07 | all | **validate + review.** `scripts/precommit.sh` (WSL, stack running); rebuild player-service, playmatch-service, gateway; full-flow script for the assessment; fresh-session `flow-reviewer`, `scope-guardian`, `privacy-reviewer`; fix rounds; `review.md`. TC-16 is the owner's browser check. | `DONE` |

## Test cases

Approved at Gate 2 together with the tasks. Oracle = where the expected value comes from.

| TC | Covers | Layer | Given | When | Then (status, body, rows, message) | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | IT (player, `HostAssessmentIT`) | guest profile band 2 `SELF_REPORTED` | `POST /internal/v1/players/{id}/assessments` `{gameId G, reviewerUserId H, band 3, bandStatus OBSERVED, note "Good movement"}` | `201 {"band":3,"bandStatus":"OBSERVED"}`; one `skill_assessment` row (source `HOST`, reviewer H, game G, band 3, note, `answers` NULL, `created_at` = clock); profile band 3 / `OBSERVED` | §4, §12 |
| TC-02 | AC-01 | IT (player) | profile with `current_band` NULL (unknown guest) | assessment band 1 `CONFIRMED`, no note | `201`; profile band 1 / `CONFIRMED`; row with `note` NULL | §4, design §5, D-5 |
| TC-03 | AC-01 | IT (player) | two assessments in a row (3 OBSERVED, then 2 CONFIRMED) | — | two rows; profile holds the latest (2 / `CONFIRMED`); a lower level is accepted (no automatic rule) | design §4, §5 |
| TC-04 | AC-03 | IT (player) | — | band 0 / 5 / null; status `SELF_REPORTED` / `X`; note of 301 characters; note with a control character other than a line break (e.g. a tab); unknown player id; not JSON | `400` for each bad body, `404` unknown player; zero new rows, profile unchanged | §12 checks, design §3.1 |
| TC-05 | AC-01 | IT (player) | a valid body for an unknown player id | `POST` | `404`; zero `skill_assessment` rows for that id (the insert never happens without the locked profile row) | design §4 "both or neither" — `agent-derived` |
| TC-06 | AC-01 | IT (playmatch, `HostAssessmentIT`) | doubles game hosted by H; READY member P | host H posts `{attendanceId P, band 4, bandStatus CONFIRMED, note}` with a test identity token | `201 {"attendanceId":P,"band":4,"bandStatus":"CONFIRMED"}`, `no-store`; player stub got one call to `/internal/v1/players/{P's player id}/assessments` with `gameId`, `reviewerUserId` = H, band, status, note; no playmatch table changed | §13, design §3 |
| TC-07 | AC-01 | IT (playmatch) | attendance in `PENDING`, `RESTING`, `ASSIGNED`, `PLAYING` | host posts | each `201` | design D-3 |
| TC-08 | AC-02 | IT (playmatch) | — | other account's token; no token; attendance of another game; unknown attendance; malformed game id | `403 FORBIDDEN`; `401`; `404`; `404`; `404` — player stub not called | §3, §13, privacy-auth.md |
| TC-09 | AC-03 | IT (playmatch) | — | bad band / status / note / missing `attendanceId` / not JSON | `400`, stub not called | design §3.1 |
| TC-10 | AC-05 | IT (playmatch) | attendance `LEFT`; separately a `CLOSED` game | host posts | `409 STATE_CONFLICT`, stub not called | design D-3, D-4, §11 |
| TC-11 | AC-01 | IT (playmatch) | player stub answers 404 / 500 / closed port / unreadable body | host posts | `404` / `503` / `503` / `503`; exactly one call (no retry) | AD-15, design D-6 |
| TC-12 | AC-02 | IT (`PlaymatchServiceAccessIT`, `PlayerServiceAccessIT`, gateway `GatewayAccessMatrixIT`) | new routes | each caller kind / method | host route: anonymous `401`, account reaches the controller with a token; internal player route open for POST only, other methods `401`; gateway never routes `/internal/**` | AD-09, AD-14 |
| TC-13 | AC-01 | IT (playmatch) | player stub returns band 4 for P after the assessment | `POST /api/v1/host/games/G/suggestions` | the level used for P in the proposal input is 4 (assert via reason/warning or the snapshot helper already used in `MatchSuggestionsIT`) | design §1 "next suggestion uses the new level" |
| TC-14 | AC-04 | IT (playmatch + gateway allowlists) | an assessment stored | public summary, P's `/me` | no `band`, `bandStatus`, `note` keys; existing `JsonAllowlist` assertions pass unchanged | §3, §4, privacy-auth.md |
| TC-15 | AC-06 | unit (Vitest, `assess.test.ts`) | form states | `canSave`, `BAND_OPTIONS`, note counter | Save only with a level and a status; four options in order Level 1 · Starter … Level 4 · Strong with values 1–4; counter counts characters after trim; > 300 blocks Save | design §7 copy (owner-approved) |
| TC-16 | AC-06 | visual (owner, running stack) | host board on a phone-size window | "Set level" on a player → choose Level 3 · Steady, Observed, note → Save; repeat with keyboard only (Tab/Space/Enter/Escape) | panel closes, chip shows "Level 3" + "Observed"; keyboard works; Cancel/Escape returns focus to the row button | §16 accessibility, design §7 — human check |
| TC-17 | AC-01…AC-05 | full flow (running stack, script) | host + seeded game | assess a member (201), read board (new level + status), suggestions still work, other account (403), LEFT player (409), `player.skill_assessment` has the row with source `HOST` | as listed | §13, design |

TC-05 note: a failure *between* the insert and the update cannot be produced from outside without test-only code, so "both or neither" is shown by the single `@Transactional` method (code review) plus TC-05. Marked `agent-derived` for the owner to challenge.

## Files

| File | Added / changed | Why |
|---|---|---|
| `backend/services/player-service/src/main/java/com/faircourt/player/assessment/{HostAssessmentInternalController,SkillAssessmentService,RecordHostAssessmentRequest,HostAssessmentResult,BandStatus}.java` | added | T01 |
| `backend/services/player-service/src/main/java/com/faircourt/player/security/SecurityConfig.java` | changed | T01 |
| `backend/services/player-service/src/test/java/com/faircourt/player/assessment/HostAssessmentIT.java` | added | T01 |
| `backend/services/player-service/src/test/java/com/faircourt/player/PlayerServiceAccessIT.java` | changed | T01 |
| `backend/services/playmatch-service/src/main/java/com/faircourt/playmatch/assessment/{HostAssessmentController,AssessmentService,RecordAssessmentRequest,HostAssessmentResponse,BandStatus}.java` | added | T02 |
| `backend/services/playmatch-service/src/main/java/com/faircourt/playmatch/guest/PlayerClient.java`, `security/SecurityConfig.java` | changed | T02 |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/HostAssessmentIT.java` | added | T02, T04 |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/{PlaymatchServiceAccessIT,MatchSuggestionsIT}.java` | changed | T02, T04 (`PublicGameIT` not needed, see Deviations) |
| `backend/services/player-service/src/main/java/com/faircourt/player/common/ClockConfig.java` | added | T01 (internal structure: `Clock` bean, see Deviations) |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/routing/GatewayRouteTable.java`, test `GatewayAccessMatrixIT.java` | changed | T03 |
| `frontend/src/api/types.ts`, `api/host.ts`, `copy/en.ts`, `components/PlayerChip.tsx`, `features/host-board/{PlayerList,HostBoardPage}.tsx` | changed | T05 |
| `frontend/src/features/host-board/{AssessPanel.tsx,assess.ts,assess.test.ts}` | added | T05 |
| `API Document/backend.md`, `API Document/frontend.md`, `.claude/flow/maps/api-routes.md`, `.claude/flow/maps/index.md` | changed | T06 |
| `planning/sprint05-player-loop/host-assessment/review.md` | added | T07 |

Deleted files: none. No migration, no new library, no new environment variable, no new port.

## Commands executed

Only commands that were actually run, with their real result. Machine: Windows PC, Docker in WSL (Ubuntu 24.04).

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-11-30 | Windows (Git Bash) | `git switch -c feature/host-assessment` (from `feature/match-feedback` at `7fd5e21`) | PASS |
| 2026-11-30 | WSL (backend implementer) | `docker compose run --rm --build backend-format` | PASS |
| 2026-11-30 | WSL (backend implementer) | `docker compose --profile test run --rm --build backend-test mvn -B -pl services/player-service,services/playmatch-service,services/gateway -am verify` | first run FAIL (own draft of a gateway test asserted 401 for a signed-in POST to an internal path; moved to the anonymous phase), rerun PASS (player `HostAssessmentIT` 6, `PlayerServiceAccessIT` 6; playmatch `HostAssessmentIT` 8, `PlaymatchServiceAccessIT` 15, `MatchSuggestionsIT` 15; gateway `GatewayAccessMatrixIT` 22) |
| 2026-11-30 | WSL (frontend implementer) | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` | first run FAIL (tsc: new `onAssess` prop not passed), rerun PASS (Vitest 29) |
| 2026-11-30 | WSL | `bash scripts/precommit.sh` (dev stack running) | PASS (`PIPELINE OK`, 8 modules) |
| 2026-11-30 | WSL | `docker compose up -d --build gateway player-service playmatch-service` + full-flow script (local scratch file, not in the repo; steps below) | runs 1–3 FAIL in the script, not the product: (1) attendance lookup by the wrong display name ("player1" instead of the seeded "Player 1"); (2) the whole stack had just restarted (WSL), login 503 while services started; script fixed and stack waited for; run 4 `E2E OK` (15/15) |
| 2026-11-30 | WSL (fix round 1) | `backend-format`; `mvn -B -pl services/player-service,services/playmatch-service -am verify`; frontend format/test/build | all PASS |
| 2026-11-30 | WSL | after fix round 1: `bash scripts/precommit.sh`; `docker compose up -d --build playmatch-service`; assessment script; Match-fit feedback script; assessment script again | `PIPELINE OK`; healthy; assessment 14/15 on the first run right after the rebuild (failing check not captured), feedback `E2E OK` (regression), assessment `E2E OK` 15/15 |
| 2026-11-30 | WSL | after review round 2 fixes (refresh instead of reload after Save, Cancel disabled while saving, stale doc text): `bash scripts/precommit.sh` + assessment full-flow script | `PIPELINE OK` (8 modules); `E2E OK` 15/15 |
| 2026-11-30 | WSL | after the owner's copy decision (`statusLabel`): `docker compose run --rm --no-deps frontend sh -c "npm run format:check && npm test && npm run build"` | PASS |

Full-flow script steps: host creates a doubles game; player1–5 join → board shows Player 1 at level 1 `SELF_REPORTED` → host sets Player 1 to level 4 `CONFIRMED` with a note → `201 {"attendanceId","band":4,"bandStatus":"CONFIRMED"}` → board shows `4/CONFIRMED` → suggestions still `200` → player2 (not host) `403`, anonymous `401` → band 5 `400`, `SELF_REPORTED` `400` → Player 5 marked Left → assessing them `409` → Player 1's `/me` and the public page contain no band, note or note text → `player.skill_assessment` has one row `HOST/4/reviewer set/note` → frontend serves the new strings.

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01…TC-03, TC-05…TC-07, TC-11, TC-13, TC-17 | `PASS` | player + playmatch `HostAssessmentIT`, `MatchSuggestionsIT` in precommit 2026-11-30; full flow 201, board `4/CONFIRMED`, DB row |
| AC-02 | TC-08, TC-12, TC-17 | `PASS` | `HostAssessmentIT`, three access ITs; full flow 403 / 401 |
| AC-03 | TC-04, TC-09 | `PASS` | `HostAssessmentIT` (both services), incl. the exact 300-character note; full flow band 5 / `SELF_REPORTED` 400 |
| AC-04 | TC-14 | `PASS` | playmatch `HostAssessmentIT` (public page + own attendance after an assessment) — a regression guard, since playmatch holds no level data; full flow `/me` and public page without level or note |
| AC-05 | TC-10, TC-17 | `PASS` | `HostAssessmentIT` (LEFT and CLOSED → 409, no call to player-service); full flow LEFT 409 |
| AC-06 | TC-15 (Vitest) `PASS`; TC-16 browser check | `PASS` | 2026-12-01, headless Chrome (DevTools protocol, Windows) against the WSL stack, scratch scripts not in the repo: "Set level" opens a modal dialog titled "Level for <name>" with focus inside; Escape closes it and focus returns to "Set level"; four levels + Observed / Confirmed shown; the panel fits at 320 px with a long name (screenshot checked) |

## Deviations from the design

- **Extra file:** player-service `common/ClockConfig.java` (player-service had no `Clock` bean; same as the other services). Internal structure, recorded here (CLAUDE.md hard rule 2).
- **TC-14 location:** in playmatch `HostAssessmentIT`, not `PublicGameIT` (T04 allowed either); `PublicGameIT` unchanged. It reads the public page and the internal own-attendance answer.
- **TC-11 "closed port":** simulated by the stub closing the connection without an answer (503, one call).
- **Check order on the host route:** 401 → `requireHost` (404 unknown game / 403 other account) → body 400 → game `CLOSED` 409 → attendance not in game 404 → `LEFT` 409. Messages of the two 409s: "This game is closed.", "This player has left the game." (API messages, same pattern as `AttendanceService`; the page shows its own approved copy).
- **Frontend:** "Set level" is hidden also when the game is `CLOSED` (the server answers 409 there, D-4). On 409 and on any other error the panel stays open (conflict text or the existing error banner inside it) and the board refreshes without the loading state, so the typed form is kept (fixed in review round 1). Own native `<dialog>` instead of `ConfirmDialog` (that one only has a fixed text and two buttons); bottom sheet on phones, 480 px dialog from 768 px.
- **"Observed"/"Confirmed" tag** is on the shared `PlayerChip`, so it also shows on the host match-review page (host only).
- **Status group name:** owner approved "How sure are you?" (`hostBoard.statusLabel`, `aria-label`) on 2026-11-30.
- **Open (low):** Package cycle `playmatch.guest.PlayerClient` ↔ `playmatch.assessment` (`BandStatus`) left as is. A host can assess a player whose "Mark as left" lands between the check and the write (no lock across services; playmatch writes nothing).
