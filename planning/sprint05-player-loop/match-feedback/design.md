# F13 design — Match-fit feedback

Status: `APPROVED` (2026-11-30, by owner: all recommendations and the copy table)

Branch: `feature/match-feedback`, cut from `feature/my-match-assignment` (My game is not merged to `main` yet; review base = that branch).

## 1. Summary

After a match is **finished**, each of its players gets one private, one-tap question on the My game page: *Too easy / About right / Too hard* (§4). One answer per player per match. Nobody else sees it; no statistics are shown in the app (the owner reads pilot numbers from the database, §8).

What changes:

- **New service `rating-service`** (planned since the service split, AD-11: owns `match_feedback`, built in S05). Own schema `rating`, own Flyway, no host port, same Dockerfile with `MODULE=rating-service`. It stores the answer after asking playmatch-service whether the caller really played that finished match.
- **Gateway** answers `POST /api/v1/games/{gameId}/me/feedback` itself (like `/me`, because only the gateway can read the guest cookie), then calls rating-service.
- **`/me` gains `feedbackDue`**: the caller's own last finished match that is still unanswered (`matchId`, `matchNo`, `courtNo`), else `null`. This is how the player learns the `matchId` that §13 requires in the body (the open matchId question).
- **Frontend**: "How was the match?" card with three buttons under the Ready card; disappears after the answer.

Reusable pieces added: `rating-service` skeleton (health, error model, schema boundary test, access test) that later rating features (Elo, rankings — later backlog) build on.

## 2. Blueprint references

- §4: "ask each player a **one-tap match fit** question after a game: *Too easy / About right / Too hard*. This is feedback on the **match**, not a public vote on someone's ability."
- §6 My game: "private match-fit prompt afterward"; copy `How was the match?`.
- §12: `match_feedback (match_id, attendance_id, fit CHECK IN ('TOO_EASY','ABOUT_RIGHT','TOO_HARD'), created_at, PRIMARY KEY (match_id, attendance_id), FOREIGN KEY → match_player)`; invariant "feedback comes from a participant after match completion".
- §13: "`POST /sessions/{sessionId}/me/feedback` — Participant — Body includes `matchId` and fit answer; verify this identity was in that finished match; one answer per player/match."
- §16: "Host page does not show player-only feedback as a public statistic."
- §17 step 4: "Player loop: assignment page, 15-second visible-page refresh, match status, feedback."
- System design (2026-11-17): `match_feedback` in schema `rating`, "FK to `match_player` removed; the participant check is a call to playmatch-service"; "Feedback (F13): rating → playmatch: ask playmatch whether the caller played that finished match, then store; 503; duplicate → 409".

## 3. API contract

### 3.1 `POST /api/v1/games/{gameId}/me/feedback` (new public route, §13)

| Item | Value |
|---|---|
| Route | `POST /api/v1/games/{gameId}/me/feedback`; gateway route table: local, access `PLAYER`, CSRF required |
| Caller | participant of that finished match: member or scoped guest |
| Identity source | account session wins, else guest cookie resolved by auth-service (same code path as `/me`); never an id from the body |
| Access check | rating-service asks playmatch: does the resolved caller have an attendance row in `gameId` **and** a `match_player` row in `matchId` of that game? |
| Request | `{"matchId": "<uuid>", "fit": "TOO_EASY" \| "ABOUT_RIGHT" \| "TOO_HARD"}`; both required; JSON only |
| Response | `201 Created`, `Cache-Control: no-store`, body `{"fit": "ABOUT_RIGHT"}` |
| Allowed response keys | `fit` |
| Errors | `401 UNAUTHENTICATED` (no credential) · `401 GUEST_ACCESS_EXPIRED` (stale guest cookie) · `403 CSRF_TOKEN_INVALID` · `400 VALIDATION_FAILED` (missing/malformed `matchId`, unknown `fit`, not JSON) · `404 NOT_FOUND` (unknown game, caller has no row in the game, match not in this game, or caller not in that match — one answer, no hint which) · `409 STATE_CONFLICT` (match is `PLANNED`, `ACTIVE` or `CANCELLED`; or this player already answered this match) · `503 SERVICE_UNAVAILABLE` (auth, player, playmatch or rating down) |

### 3.2 `GET /api/v1/games/{gameId}/me` (changed response, additive)

| Item | Value |
|---|---|
| Response | `{"attendanceState": …, "assignment": … , "feedbackDue": null \| {"matchId": "<uuid>", "matchNo": int, "courtNo": int}}` |
| Allowed response keys | My game keys + `feedbackDue`, `feedbackDue.matchId`, `feedbackDue.matchNo`, `feedbackDue.courtNo` |
| Rule | `feedbackDue` is set only when: the caller has **no** unreleased match, **and** the caller's most recently released match is `FINISHED` (not `CANCELLED`), **and** rating-service has no answer for (that match, this attendance). Only that one match is offered; older unanswered matches are not. |
| rating-service down | `/me` still answers with `feedbackDue: null` (prompt hidden, the rest of the page works); see D-3 |

`matchId` here is the caller's **own** match; it reveals no other player.

### 3.3 Internal routes (new, AD-15 — listed here for approval)

| Route | Called by → owner | Request | Answer | Errors |
|---|---|---|---|---|
| `POST /internal/v1/games/{gameId}/feedback` | gateway → rating | `{"userId"\|"attendanceId": uuid (exactly one), "matchId": uuid, "fit": …}` | `201 {"fit"}` | 400, 404, 409, 503 as in 3.1 |
| `GET /internal/v1/feedback/answered?matchId=&attendanceId=` | gateway → rating | query | `200 {"answered": bool}` | 400 |
| `GET /internal/v1/games/{gameId}/matches/{matchId}/participant?userId=\|attendanceId=` | rating → playmatch | query (exactly one id) | `200 {"attendanceId": uuid, "matchState": "PLANNED\|ACTIVE\|FINISHED\|CANCELLED"}` | 404 (no row / not in match / other game), 400, 503 (player-service down for a member) |
| `GET /internal/v1/games/{gameId}/my-attendance` (existing, changed) | gateway → playmatch | unchanged | adds `attendanceId` (for the gateway only, never sent to the browser) and `lastFinishedMatch: null \| {matchId, matchNo, courtNo}` | unchanged |

The ids in internal queries name the caller the gateway resolved, same pattern as the existing `my-attendance` route (moving these to the identity token is the existing backlog item).

## 4. Data and transactions

- **rating schema, `V1__match_feedback.sql`** (new service, first migration):

  ```sql
  CREATE TABLE match_feedback (
    match_id UUID NOT NULL,
    attendance_id UUID NOT NULL,
    fit VARCHAR(11) NOT NULL CHECK (fit IN ('TOO_EASY','ABOUT_RIGHT','TOO_HARD')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (match_id, attendance_id)
  );
  ```

  Same columns as §12 minus the foreign key to `match_player` (other schema, AD-12; system design §4). `VARCHAR(11)` instead of §12's `VARCHAR(10)`: `'ABOUT_RIGHT'` has 11 characters and would not fit — a blueprint typo, see D-5.
- Write: one `INSERT` in one transaction in rating-service, `created_at` from the injected `Clock`. The primary key is the "one answer per player/match" guard: a second answer (also two parallel ones) hits the key → `409 STATE_CONFLICT`, nothing changed. No retry.
- The participant check (playmatch) happens **before** the insert, outside rating's transaction. A match is `FINISHED` only as a final state (§11), so it cannot change back between check and insert.
- playmatch reads (no writes): `attendance`, `match_player`, `play_match`. `lastFinishedMatch` = the caller's `match_player` row with the latest `released_at`, joined to its `play_match`, only if `state = 'FINISHED'` and the caller has no row with `released_at IS NULL`. Added to the existing single `my-attendance` SQL statement (one snapshot).
- No change to playmatch, auth or player tables; no migration outside rating.

## 5. Domain rules and state transitions

- No new state. `FeedbackFit` enum: `TOO_EASY`, `ABOUT_RIGHT`, `TOO_HARD` (= DB check values).
- Allowed only for match state `FINISHED`. `CANCELLED` matches never ask for feedback (nobody played a full match).
- The caller's attendance state does not matter for answering (a player marked `LEFT` after the match may still answer that match).
- Prompt lifetime: shown from finish until the player answers **or** gets their next match (then `lastFinishedMatch` points to the new match after it finishes). No "Not now" button (D-2).

## 6. Backend components

| Service / file | New/changed | Pattern | Notes |
|---|---|---|---|
| `backend/services/rating-service/` (pom, `RatingServiceApplication`, `application.yaml`, `db/migration/V1__match_feedback.sql`) | new | service skeleton copied from player-service | DB block per conventions (url + username in yaml, password from env), Flyway on schema `rating` |
| `rating/feedback/FeedbackController` | new | thin internal controller | `POST /internal/v1/games/{gameId}/feedback`, `GET /internal/v1/feedback/answered` |
| `rating/feedback/FeedbackService` | new | command service, `@Transactional` | participant check via `PlaymatchClient`, then insert; PK violation → `ApiException(STATE_CONFLICT)` |
| `rating/feedback/FeedbackFit`, `GiveFeedbackRequest`, `FeedbackResponse`, `FeedbackAnsweredResponse` | new | enum / records | |
| `rating/playmatch/PlaymatchClient` | new | `RestClient`, 2 s / 5 s timeouts | 404 → `NOT_FOUND`, down → `SERVICE_UNAVAILABLE` |
| `backend/pom.xml` | changed | aggregator | add module `services/rating-service` |
| `compose.yaml` | changed | `*db-service` block | service `rating-service` (`MODULE: rating-service`, `PLAYMATCH_URL`), no published port; gateway gets `RATING_URL` |
| `.env.example` | unchanged | — | no new variable needed (defaults in compose) |
| playmatch `match/MatchParticipantController` + `MatchParticipantQuery` | new | internal controller + `*Query` | participant route of 3.3 |
| playmatch `attendance/MyAttendanceQuery`, `MyAttendanceResponse` | changed | | `attendanceId` + `lastFinishedMatch` in the internal answer |
| gateway `player/FeedbackController` (or a method in `PlayerAccessController`) | new | local route | identity like `/me`, then `RatingClient.give` |
| gateway `player/RatingClient` | new | `RestClient` | give + answered |
| gateway `player/MyAttendanceResponse` | changed | | `feedbackDue`; built from playmatch `lastFinishedMatch` + rating `answered` |
| gateway `routing/GatewayRouteTable` | changed | | `my-feedback`: `POST /api/v1/games/*/me/feedback`, `PLAYER` |

## 7. Frontend

- Route: `/my/games/:gameId` (unchanged); data: `GET /me` (now with `feedbackDue`) + `POST /me/feedback`.
- Components:
  - `features/my-game/FeedbackCard.tsx` (new): heading "How was the match?", line "Match {n} · Court {n}", three real `<button>`s (≥ 44 px, one per row on phones, in a row from 768 px), disabled while saving.
  - `api/attendance.ts` (or `api/feedback.ts`): `giveFeedback(gameId, matchId, fit)`; `api/types.ts`: `FeedbackFit`, `FeedbackDue`, `MyAttendance.feedbackDue`.
  - `MyGamePage.tsx`: shows `FeedbackCard` under the state card when `feedbackDue` is set; on success shows the thank-you line and calls `refresh()`; on `409` calls `refresh()` (prompt goes away); other errors → `ErrorBanner` inside the card.
- States: mutation `idle / saving / success / conflict / error` with exhaustive switch.
- Polling unchanged (15 s); a poll after the answer returns `feedbackDue: null`.

### Copy

| Key | Text | Source (§ quote) or NEW | Approved |
|---|---|---|---|
| `myGame.feedbackTitle` | How was the match? | §6 `How was the match?` | 2026-11-30 |
| `myGame.feedbackMatch(n, c)` | Match {n} · Court {c} | NEW (reuses the My game words "Match", "Court") | 2026-11-30 |
| `myGame.fitTooEasy` | Too easy | §4 | 2026-11-30 |
| `myGame.fitAboutRight` | About right | §4 | 2026-11-30 |
| `myGame.fitTooHard` | Too hard | §4 | 2026-11-30 |
| `myGame.feedbackPrivate` | Only you see this answer. | NEW (§4 "not a public vote") | 2026-11-30 |
| `myGame.feedbackThanks` | Thanks, noted. | NEW | 2026-11-30 |

## 8. Security and privacy checklist

- [x] Identity only from account session / guest cookie (gateway); the body's `matchId` names the target match, never the caller
- [x] Participant check in the owning service (playmatch) for every write; non-participant = 404 (no hint whether the match exists)
- [x] `/me` and the feedback answer carry only the caller's own data (allowlists)
- [x] CSRF on for the write; no CORS change; JSON-only body
- [x] No answer is shown to anyone else; no host or public statistic (§16)
- [x] rating-service publishes no host port; gateway never routes `/internal/**`
- [x] No personal data in logs (no name; `fit` is not logged)

## 9. Test plan (draft — exact cases at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | Participant (guest and member) of a FINISHED match → 201, one row with that attendance id and fit | rating IT (playmatch stubbed) + playmatch IT for the participant route |
| TC-02 | AC-02 | Anonymous → 401; other player of the game / player of another game / unknown match → 404, no row | gateway IT, rating IT, playmatch IT |
| TC-03 | AC-03 | Match PLANNED / ACTIVE / CANCELLED → 409, no row; second answer → 409, row unchanged; two parallel answers → one row | rating IT |
| TC-04 | AC-04 | Bad `fit`, missing / malformed `matchId`, no CSRF → 400 / 403, nothing forwarded | gateway IT, rating IT |
| TC-05 | AC-06 | `/me`: `feedbackDue` set after finish, `null` after the answer, `null` after a cancelled match, `null` while in a new match, `null` when rating is down; allowlist | gateway IT, playmatch IT |
| TC-06 | AC-07 | rating-service: schema boundary test, access test (internal routes only), health | rating tests |
| TC-07 | AC-05 | Browser: prompt after finish, disappears after one tap, thank-you line | owner visual + full-flow script |

New/updated acceptance criteria: AC-06 (`feedbackDue` in `/me`), AC-07 (rating-service runs on its own: start, rebuild, logs, health — the service-split rule).

## 10. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 (= the open matchId question) | How does the player name the finished match? | (a) `/me` gets `feedbackDue: {matchId, matchNo, courtNo}`; body sends `matchId` as §13 says · (b) body sends `matchNo` instead of `matchId` (deviates from §13), page still needs to know which match is due | **(a)**: keeps §13's body unchanged; `matchId` is the caller's own match, so no privacy cost; the page needs "which match is due" in either option anyway |
| D-2 | Can the player dismiss the prompt without answering? | (a) no button; prompt stays until answered or the next match starts · (b) "Not now" hides it for this page visit (new copy, not stored) · (c) "Not now" stored (needs a new value or table) | **(a)**: §4 asks for one tap; no new copy or storage; the card is small and under the main card |
| D-3 | `/me` when rating-service is down | (a) `/me` still works, `feedbackDue: null` · (b) whole `/me` → 503 | **(a)**: the court/match card matters more than the prompt during play; the feedback POST itself still answers 503 honestly |
| D-4 | Non-participant answer code (README AC-02 "403/404") | 403 · 404 | **404**: privacy-auth "404 unknown or private resource not visible"; no hint that the match exists |
| D-5 | §12 says `fit VARCHAR(10)` but `'ABOUT_RIGHT'` is 11 characters | (a) `VARCHAR(11)` · (b) keep 10 and break inserts | **(a)**: obvious typo in the blueprint; recorded as a deviation |
| D-6 | New service and Compose entry `rating-service` (no host port, ~ one more JVM in RAM) | approve · defer | Approve: already in the accepted architecture (AD-11, S05); RAM use measured and recorded at build |
| D-7 | Copy texts marked NEW in §7 | approve / change | Approve or give your wording |

## 11. Out of scope

- Showing feedback to the host or as statistics (§16; owner reads the DB for pilot metrics, §8).
- Feedback for older unanswered matches, editing an answer, comments.
- Host override reasons ("record why they overrode a suggestion", §4) → not in §13; later backlog if wanted.
- Elo, rankings, peer voting (§2 explicitly later).
- Kafka events (`MatchFinished` → rating) — AD-17, later.
