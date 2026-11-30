# F14 design — Host skill assessment

Status: `APPROVED` (2026-11-30, by owner: all recommendations and the copy table)

Branch: `feature/host-assessment`, cut from `feature/match-feedback` at `7fd5e21` (My game and Match-fit feedback are not merged to `main` yet; review base = `feature/match-feedback`).

## 1. Summary

Today a player's level on the host board is whatever the guest questionnaire gave (or the seeded member level), shown as "Level n" with a "Provisional" tag while it is only self-reported. The host cannot change it.

After this feature the host can, from a player row on the host board, record a short private observation for that player in this game and set their level:

- pick one of the four levels (§4 band names), mark it **Observed** or **Confirmed**, optionally add a note (≤ 300 characters);
- the player's profile gets the new level and status at once; the board shows them, and the **next suggestion** uses the new level (suggestions already read levels from player-service on every call).

Nothing is shown to the player (§4 "the player-facing page stays focused on their own match/court"; player profile is "later", §6). No automatic level change from results (§4).

Where it runs:

- **playmatch-service** answers the host route (all host routes live there; it owns `game.host_user_id` and the attendance row): `AccessPolicy.requireHost`, finds the attendance in this game and its `player_id`, then calls player-service.
- **player-service** (owns `player_profile` and `skill_assessment`) stores the assessment and updates the profile in **one local transaction** through a new internal route.
- Only one service writes, so no compensation step is needed (AD-16).

## 2. Blueprint references

- §4: "After 2–3 games, the host can record a short, private observation on serve/return, rally consistency, movement and doubles positioning, then confirm or adjust one band." "Do not automatically downgrade someone after one loss." "Store a simple status: `SELF_REPORTED`, `OBSERVED`, `CONFIRMED`; no opaque confidence percentage in the MVP." Band names: Starter, Developing, Steady, Strong.
- §4: "In the MVP the host sees the private band and evidence status for matching; the player-facing page stays focused on their own match/court."
- §6: "Player profile — later: Own band, assessment history and review request — Out of MVP".
- §12: `player_profile.current_band SMALLINT 1–4`, `band_status ('SELF_REPORTED','OBSERVED','CONFIRMED')`; `skill_assessment (id, player_id, session_id, source 'SELF'|'HOST', reviewer_user_id, answers JSONB, band 1–4, note VARCHAR(300), created_at)` with check "`source = 'HOST'` ⇒ `reviewer_user_id IS NOT NULL`"; index `(player_id, created_at DESC)`.
- §13: "`POST /host/sessions/{sessionId}/assessments` — Host — Record observation and update current private band."
- §3: private skill evidence — host only.

## 3. API contract

### 3.1 `POST /api/v1/host/games/{gameId}/assessments` (new public route, §13)

| Item | Value |
|---|---|
| Route | `POST /api/v1/host/games/{gameId}/assessments`; gateway route `host-assessments`, access `HOST`, routed to playmatch-service with the identity token (aud = playmatch, method + path bound) |
| Caller | this game's host |
| Identity source | account session → identity token → `CallerIdentity` (never an id in the body) |
| Access check | `AccessPolicy.requireHost(caller, gameId)`; target attendance must belong to `gameId` |
| Request | `{"attendanceId": "<uuid>", "band": 1-4, "bandStatus": "OBSERVED" \| "CONFIRMED", "note": "<optional, ≤ 300 characters after trim, no control characters except line breaks>"}`; JSON only; `attendanceId` names the **target**, not the caller |
| Response | `201 Created`, `Cache-Control: no-store`: `{"attendanceId": "<uuid>", "band": 3, "bandStatus": "OBSERVED"}` (host-only answer; note not echoed) |
| Errors | `401 UNAUTHENTICATED` (no account) · `403 CSRF_TOKEN_INVALID` · `403 FORBIDDEN` (signed in, not this game's host) · `404 NOT_FOUND` (unknown game, or attendance not in this game) · `400 VALIDATION_FAILED` (band outside 1–4, other status, note > 300, bad id, not JSON) · `409 STATE_CONFLICT` (attendance is `LEFT`, D-3; game `CLOSED`, D-4) · `503 SERVICE_UNAVAILABLE` (player-service down) |

### 3.2 Internal route (new, AD-15 — listed for approval)

| Route | Called by → owner | Request | Answer | Errors |
|---|---|---|---|---|
| `POST /internal/v1/players/{playerId}/assessments` | playmatch → player | `{"gameId", "reviewerUserId", "band", "bandStatus", "note"}` (already validated by playmatch; player-service validates again) | `201 {"band", "bandStatus"}` | 400, 404 (unknown player), 503 |

`reviewerUserId` is the host account playmatch resolved from the identity token, same pattern as the existing internal routes that take resolved ids.

### 3.3 Host board (unchanged route, changed display only)

`GET /api/v1/host/games/{gameId}/board` already returns `band` and `bandStatus` per player. No API change.

## 4. Data and transactions

- **No migration.** `skill_assessment` and `player_profile` exist in schema `player` since the service split (player V1; V2 renamed `skill_assessment.session_id` → `game_id`, checked 2026-11-30).
- player-service, one `@Transactional` command:
  1. lock the profile row (`SELECT … FOR UPDATE`; unknown → 404);
  2. `INSERT INTO skill_assessment (id, player_id, game_id, source 'HOST', reviewer_user_id, answers NULL, band, note, created_at = clock)`;
  3. `UPDATE player_profile SET current_band = :band, band_status = :status`.
  Both or neither.
- playmatch-service writes nothing: reads `game` (host, state) and `attendance` (game, state, `player_id`), then one call to player-service. No retry of the write (AD-15); a timeout after player-service committed is answered 503 although the change is stored — the host sees it on the next board read (D-6).
- Several assessments per player per game are allowed (history rows); the profile always holds the latest.

## 5. Domain rules

- `bandStatus` from the host is `OBSERVED` or `CONFIRMED` only; `SELF_REPORTED` comes only from the questionnaire.
- A guest with an unknown level (`band = null`) can get a level this way.
- The host may set any level up or down; the app never changes a level by itself (§4).
- Assessable attendance states: `PENDING`, `READY`, `RESTING`, `ASSIGNED`, `PLAYING` (D-3). The board row action is offered in the same states.
- A changed level affects only **future** suggestions; a match already confirmed keeps its players.

## 6. Backend components

| Service / file | New/changed | Pattern | Notes |
|---|---|---|---|
| playmatch `assessment/HostAssessmentController` | new | thin host controller | `POST /api/v1/host/games/{gameId}/assessments`, `CallerIdentity` |
| playmatch `assessment/AssessmentService` | new | command service (no local write) | `requireHost`, attendance lookup, state checks, `PlayerClient.recordAssessment` |
| playmatch `assessment/RecordAssessmentRequest`, `HostAssessmentResponse`, `BandStatus` | new | records / enum | |
| playmatch `player/PlayerClient` | changed | `RestClient` | new call; 404 → `NOT_FOUND`, down → `SERVICE_UNAVAILABLE` |
| playmatch `security/SecurityConfig` | changed | | route needs the identity token like other host routes |
| player `assessment/HostAssessmentInternalController`, `SkillAssessmentService`, request/response records | new | internal controller + `@Transactional` command | the only writer of both tables |
| player `security/SecurityConfig` | changed | | open the internal route for POST only |
| gateway `routing/GatewayRouteTable` | changed | | `host-assessments` (`POST /api/v1/host/games/*/assessments`, `HOST`, playmatch) |

## 7. Frontend

- Route: `/host/games/:gameId` (host board, unchanged URL).
- Components:
  - `features/host-board/AssessPanel.tsx` (new): opened from a new **"Set level"** button on a player row (states as in §5); a dialog/panel with the player's name, four level buttons (radio group, ≥ 44 px), two status buttons (Observed / Confirmed), an optional note (textarea, counter "n/300"), Save and Cancel. Works without drag-and-drop; real `<button>`/`<textarea>` with labels; focus moves into the panel and back to the row button on close.
  - `components/PlayerChip.tsx` (changed): next to "Level n", a small tag **"Observed"** or **"Confirmed"** (text, not colour only) instead of nothing; "Provisional" stays for self-reported levels.
  - `api/host.ts`: `recordAssessment(gameId, body)`; `api/types.ts`: `RecordAssessment`, `HostAssessment`.
  - `HostBoardPage.tsx`: on success the panel closes and the board reloads.
- States: `useMutation` `idle / saving / success / conflict / error`; Save disabled while saving and until a level and a status are chosen; `409` → short message in the panel and the board reloads; `403` → existing forbidden view.
- Layout: phones — the panel is a full-width sheet over the board; 768 px+ — a centered dialog max 480 px.

### Copy

| Key | Text | Source (§ quote) or NEW | Approved |
|---|---|---|---|
| `hostBoard.assess` | Set level | NEW | 2026-11-30 |
| `hostBoard.assessTitle(name)` | Level for {name} | NEW | 2026-11-30 |
| `hostBoard.band1` | Level 1 · Starter | §4 band name + existing "Level n" | 2026-11-30 |
| `hostBoard.band2` | Level 2 · Developing | §4 | 2026-11-30 |
| `hostBoard.band3` | Level 3 · Steady | §4 | 2026-11-30 |
| `hostBoard.band4` | Level 4 · Strong | §4 | 2026-11-30 |
| `hostBoard.statusObserved` | Observed | §4 `OBSERVED` | 2026-11-30 |
| `hostBoard.statusConfirmed` | Confirmed | §4 `CONFIRMED` | 2026-11-30 |
| `hostBoard.noteLabel` | Private note (optional) | NEW (§4 "short, private observation") | 2026-11-30 |
| `hostBoard.noteHint` | Serve/return, rally, movement, positioning. Only you see this. | NEW (§4 aspects) | 2026-11-30 |
| `hostBoard.noteCount(n)` | {n}/300 | NEW | 2026-11-30 |
| `hostBoard.save` | Save | NEW | 2026-11-30 |
| `hostBoard.cancel` | Cancel | NEW (no plain "Cancel" key exists; "Keep" is used in confirm dialogs) | 2026-11-30 |
| `hostBoard.statusLabel` | How sure are you? (accessible name of the Observed / Confirmed group) | NEW, added at Gate 3 review | 2026-11-30 |
| `hostBoard.assessConflict` | This player can't be changed now. The board was refreshed. | NEW | 2026-11-30 |

## 8. Security and privacy checklist

- [x] Identity only from the identity token; `attendanceId` in the body names the target only
- [x] `AccessPolicy.requireHost` in playmatch for this host route; attendance must be in this game
- [x] Band, status and note never reach public or player responses (existing `JsonAllowlist` tests stay green; new assertions on `/me` and the public page after an assessment)
- [x] Note never logged; not echoed in the answer
- [x] CSRF on; no CORS change; player-service publishes no port

## 9. Test plan (draft — exact cases at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | Host sets band 3 OBSERVED with a note → 201; one `skill_assessment` row (source HOST, reviewer = host, game id, note); profile band 3 / OBSERVED; board shows it | playmatch IT (player stub) + player IT |
| TC-02 | AC-01 | Next suggestion uses the new band (golden matcher case unchanged; snapshot built with the new level) | playmatch IT |
| TC-03 | AC-02 | Other account → 403; anonymous → 401; attendance of another game / unknown → 404; nothing written | playmatch IT, gateway `GatewayAccessMatrixIT`, `PlaymatchServiceAccessIT` |
| TC-04 | AC-03 | Band 0 / 5 / missing, status SELF_REPORTED / other, note 301 characters, control characters → 400; nothing written | playmatch IT, player IT |
| TC-05 | AC-04 | After an assessment: public page and the player's own `/me` contain no band, status or note | playmatch `PublicGameIT`-style + gateway allowlist |
| TC-06 | AC-05 | LEFT attendance or CLOSED game → 409, nothing written | playmatch IT |
| TC-07 | AC-01 | player-service: insert + update in one transaction (failure of the update → no assessment row) | player IT |
| TC-08 | AC-06 | Board: "Set level" → panel → choose level + status → Save → chip shows "Level n · Observed"; keyboard only works | Vitest (pure helpers) + owner browser check |

New/updated acceptance criteria: AC-05 (LEFT / closed → 409), AC-06 (board panel works on phone and with keyboard).

## 10. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Which service answers the host route? | (a) playmatch (host check + attendance there) → calls player-service to write · (b) player-service, asking playmatch "is this the host, which player is this attendance?" | **(a)**: every host route already lives in playmatch with `requireHost`; player-service keeps one plain internal write; no compensation needed |
| D-2 | What does the host record about the four aspects (serve/return, rally, movement, positioning, §4)? | (a) one optional free-text note (≤ 300) with the four aspects as a hint · (b) four 0–3 scores like the guest questionnaire, stored in `answers`, plus the note | **(a)**: one form, one tap for the level; §4 says "short observation", the level is the decision; scores per aspect can come with the player profile later |
| D-3 | Which attendance states can be assessed? | (a) all except `LEFT` · (b) only `READY`/`RESTING` · (c) all | **(a)**: the host often judges while someone plays; a player who left gets no new level in this game (409) |
| D-4 | Closed game | 409 · allow | **409**: §11 "a closed session allows read-only history" |
| D-5 | Note required? | optional · required | **optional**: §4 "short" observation; the level alone is enough to correct matching |
| D-6 | Timeout after player-service already saved | (a) answer 503, board shows the truth after reload · (b) retry | **(a)**: AD-15 forbids automatic retry of writes; the board reload reveals the stored level |
| D-7 | Show "Observed"/"Confirmed" on the board chip? | show · hide | **show**: §4 "host sees the private band and evidence status"; text tag, not colour only |
| D-8 | Copy table in §7 | approve / change | Approve or give your wording |

## 11. Out of scope

- Player-facing level, assessment history, review request (§6 "later").
- Automatic level changes from results or feedback (§4 forbids).
- Per-aspect scores (D-2 b) → later backlog if wanted.
- Recording why the host overrode a suggestion (§4 mention, no §13 route) → later backlog.
