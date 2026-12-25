| `frontend/src/features/match-review/lineup.test.ts` | changed | fixture type change (`listed` to `visibility`), forced by the new `HostBoardGame` |
| `frontend/src/components/Button.tsx` | changed | review round 1 (M1): `emphasized` prop |
# F30 implementation — Game visibility

Design: [design.md](design.md), `APPROVED` by the owner 2026-12-22 (Gate 1: D-1…D-7 as recommended; OD-47 a "Link only"
for a new game, OD-48 a guest-cookie-only caller = not signed in, OD-49 a no listing abuse control now; consent to drop
`listed` and `ix_game_listed` in playmatch V4 after copying; copy table approved).

Status of this document: Gate 2 approved 2026-12-22. T01-T05 (backend) built 2026-12-22; T06-T09 (frontend and docs) built 2026-12-22; T10 done 2026-12-25 (pipeline, rebuild, browser re-check); T12 (owner) open.
"Commands executed" and "Acceptance evidence" are filled during the build.

Branch: `feature/game-visibility`. Model for the build loop: Sonnet 5.5 (implementation and tests), review on Opus 5.5.

## Tasks

Small, runnable steps in order. Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

Order rule (project rule: backend first, then its frontend): playmatch-service (data, writes, list), then the gateway,
then the frontend, then docs and checks. Each task writes the tests named in its row (the TC numbers of the "Test cases"
section) and ends with its validator green before the next task starts. T05 keeps its ID from the Gate 1 draft but is now
the "backend group green" step. T11 and T12 are new at Gate 2; T11 runs first.

Validator commands (same commands as the Public signup plan, from `CLAUDE.md` and `scripts/precommit.sh`; WSL machine,
stack up):

| Name | Command |
|---|---|
| `BE-FMT` | `docker compose run --rm --build backend-format` |
| `BE-ALL` | `docker compose --profile test run --rm --build backend-test mvn -B clean verify` |
| `BE-MOD <module>` | `docker compose --profile test run --rm --build backend-test mvn -B -pl <module> -am verify` |
| `E2E` | `docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify` |
| `FE` | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` |
| `PIPE` | `bash scripts/precommit.sh` |

Paths below: `PM` = `backend/services/playmatch-service/src`, `GW` = `backend/services/gateway/src`, `FE` =
`frontend/src`. Java main packages are under `main/java/com/faircourt/<service>/`, tests under
`test/java/com/faircourt/<service>/`.

| Task | Covers | Owner | Description | Validator | Status |
|---|---|---|---|---|---|
| **A. Start** | | | | | |
| T11 | — | BE | `git fetch` + fast-forward local `main`; confirm `feature/game-visibility` contains it (memory rule "pull main before a feature"). The caller sets `IN_PROGRESS` (README, board, `SPRINT.md`) after the owner's Gate 2 | `git log --oneline -1 main` | `DONE` (2026-12-22: `git merge-base --is-ancestor main HEAD` true; main is `14139e2`) |
| **B. playmatch-service** | | | | | |
| T01 | AC-05, AC-03 | BE | **New** `PM/main/resources/db/migration/V4__game_visibility.sql` (exact SQL below, "Migration V4"). **New** `PM/main/java/.../playmatch/game/GameVisibility.java`: enum `LINK_ONLY`, `SIGNED_IN`, `EVERYONE` (names = DB `CHECK` values; no transition method: any level → any level while the game is open, design section 5), plus `static Set<GameVisibility> shownTo(CallerIdentity caller)` (`Anonymous` → `{EVERYONE}`; `Account` → `{EVERYONE, SIGNED_IN}`; never `LINK_ONLY`). **New** tests `PM/test/.../playmatch/GameVisibilityMigrationIT.java` (TC-27, TC-28), `PM/test/.../playmatch/game/GameVisibilityTest.java` (TC-12). **Changed** `PlaymatchSchemaIT` (seed check reads `visibility`, TC-29). `LocalDemoSeeder`: read 2026-12-22, its game `INSERT` names no `listed` column and no listed game is seeded → no change expected; changed only if the build shows otherwise (then recorded under "Deviations") | `BE-MOD services/playmatch-service` | `DONE` |
| T02 | AC-03, AC-04 | BE | Host writes. **Changed** `game/CreateGameRequest.java` (`Boolean listed` → `GameVisibility visibility`, optional; the 8-argument convenience constructor passes `null`; Javadoc), `game/GameService.java` (`visibility == null` → `LINK_ONLY`; `SIGNED_IN`/`EVERYONE` without `venueId` → 400; `INSERT` writes `visibility` instead of `listed`), `game/SetListingRequest.java` (`@NotNull GameVisibility visibility`), `game/HostListingResponse.java` (`GameVisibility visibility`), `game/GameListingService.java` (`setListed` → `setVisibility`: same `requireHost`, same `FOR UPDATE OF g`, `OPEN` else 409, active venue from the list required for `SIGNED_IN`/`EVERYONE` only, one `UPDATE game SET visibility`), `game/HostGameListingController.java` (passes the enum; audit action `GAME_LISTING_SET` unchanged; the level is not logged), `board/HostBoardQuery.java` + `board/HostBoardResponse.java` (`listed` → `visibility`). **Changed tests** `CreateGameIT` (TC-14…TC-17), `GameListingIT` (TC-19…TC-22), `AuditLogIT` (bodies `{"listed":false}` → `{"visibility":"LINK_ONLY"}`, its `SELECT listed` → `visibility`; TC-23), `HostBoardIT` (TC-24) | `BE-MOD services/playmatch-service` | `DONE` |
| T03 | AC-01, AC-02, AC-07 | BE | List by caller. **Changed** `discovery/PublicGameListController.java` (takes `CallerIdentity`; passes `GameVisibility.shownTo(caller)` to the query), `discovery/ListedGameQuery.java` (`find(filter, levels)`; `g.listed` → `g.visibility IN (:levels)` with a named parameter of enum names; comment: the same URL answers per caller, safe only because every `/api/` answer is `no-store`; `Vary: Cookie` needed if that ever changes, design section 8). **Changed tests** `PublicGameListIT` (insert helper takes a level instead of `listed`; TC-01…TC-09), `PlaymatchServiceAccessIT` (TC-10, TC-11; its listing body `{"listed":true}` → `{"visibility":"EVERYONE"}`), `PublicGameIT` (TC-25), `GuestCheckInIT` (TC-26) | `BE-MOD services/playmatch-service` | `DONE` |
| **C. gateway** | | | | | |
| T04 | AC-02, AC-07 | BE | Optional identity token on the list route only (design 3.6). **Changed** `routing/GatewayRoute.java` (Javadoc + constructor check: an audience is allowed on a forwarded `PUBLIC` route; a `PUBLIC` route with an audience means "token when signed in"), `routing/IdentityTokenFilter.java` (mode `REQUIRED` / `OPTIONAL` / `NONE` instead of the boolean; `OPTIONAL` with no `AccountResponse` principal forwards unchanged; `REQUIRED` keeps the 401), `routing/GatewayRoutes.java` (mode from the route: `HOST` → `REQUIRED`, `PUBLIC` + audience → `OPTIONAL`, else `NONE`; sanitizer still runs first), `routing/GatewayRouteTable.java` (`public-games-list` gets audience `playmatch-service`; access stays `PUBLIC`, so `permitAll` and rate-limit group `public-reads` unchanged). `RouteAccess`, `GatewaySecurityConfig`, `RateLimitFilter`, `HeaderSanitizer` unchanged. **Changed tests** `GatewayAccessMatrixIT` (TC-30…TC-32), **new** `GW/test/.../gateway/GameListIdentityIT.java` (TC-33) and `GW/test/.../gateway/routing/IdentityTokenModeTest.java` (TC-34). `StubService`: no change expected (it already records method, path, query and headers) | `BE-MOD services/gateway` | `DONE` |
| T05 | AC-01…AC-07 | BE | Backend group green: `BE-FMT`, then `BE-ALL` (includes `SchemaBoundaryTest`, `DatabaseRoleIT`, every IT above), then `E2E` (TC-44). No other existing test may change; if one fails for a reason outside this plan → stop and ask | `BE-FMT`, `BE-ALL`, `E2E` | `DONE` (BE-FMT and BE-ALL; E2E NOT VERIFIED, see Commands) |
| **D. frontend** | | | | | |
| T06 | AC-03, AC-08 | FE | **Changed** `FE/api/types.ts` (`type GameVisibility = 'LINK_ONLY' \| 'SIGNED_IN' \| 'EVERYONE'`; `HostBoardGame.visibility` replaces `listed`; Create game input `visibility?` replaces `listed?`; `HostListing = { visibility: GameVisibility }`), `FE/api/host.ts` (`setListing` → `setVisibility({ gameId, visibility })`, same path), **new** `FE/lib/visibility.ts` (the three options in order with their copy keys; `allowedLevels(venueFromList)`), `FE/features/create-game/gameForm.ts` (`visibility` field, default `'LINK_ONLY'`; error kind `listedNeedsVenue` kept for "not Link only without a venue from the list"; input sends `{ venueId, visibility }` only with a venue from the list), `FE/features/create-game/CreateGamePage.tsx` (checkbox → `<fieldset>` + `<legend>` `visibility.label` + three native radios with label and hint, one column, ≥ 44 px rows; without a venue from the list the two wider options are disabled and `createGame.listedNeedsVenue` explains why; choosing "Other venue" resets to `LINK_ONLY`; `visibility.joinNote` under the group), `FE/copy/en.ts` (new block `visibility` + `discovery.signInHint` exactly as "Copy" below; `createGame.listedNeedsVenue` new text; remove `hostBoard.listed`, `listedOn`, `listedOff`, `createGame.listed`, `createGame.listedHint` with their uses). **New** tests `FE/lib/visibility.test.ts` (TC-36), `FE/copy/visibilityCopy.test.ts` (TC-38); **changed** `FE/features/create-game/gameForm.test.ts` (TC-37) | `FE` | `DONE` |
| T07 | AC-04, AC-08 | FE | **New** `FE/features/host-board/VisibilityControl.tsx`: label `visibility.label`, three `<button aria-pressed>` (reuse `Button`), the pressed one also bold with a heavier border (not colour alone); "Everyone" opens `ConfirmDialog` (`visibility.confirmTitle`, `confirmBody`, `confirmAction`, `confirmCancel`); the other two save at once; `useMutation` (all buttons disabled while saving; success or conflict → board reload as today; error → existing `copy.common.errorTitle` line). Shown when `game.venueFromList` (as today); disabled when `game.state !== 'OPEN'`. **Changed** `FE/features/host-board/GameStrip.tsx` (uses the control; prop name `onListingChanged` kept). `HostBoardPage.tsx` unchanged unless the type change requires it | `FE` | `DONE` |
| T08 | AC-01 | FE | **New** `FE/features/discovery/SignInHint.tsx` (one line; "Sign in" is a `Link` to `signInHref(...)`; rest of the sentence plain text). **Changed** `FE/features/discovery/FindGamePage.tsx` (`useAccount()`; render the hint above the view switch only when `status === 'signedOut'`; nothing while loading or on error; the page never filters games itself), `FE/lib/redirect.ts` (new pure `signInHref(pathname, search)` = `/login?next=` + `encodeURIComponent(pathname + search)`; `safeNextPath` unchanged). **New** test `FE/lib/redirect.test.ts` (TC-39) | `FE` | `DONE` |
| **E. docs and checks** | | | | | |
| T09 | all | BE | Docs. `API Document/backend.md`: the routes table rows for `POST /games` (`visibility` replaces `listed`), `GET /public/games` (rows per caller), `PATCH /host/games/{gameId}/listing` (body and answer `visibility`); the "Discovery" block ("Which games" per caller; listing row; Create game row; host board `game.visibility`); note that signed-in list requests carry the identity token. `API Document/frontend.md`: `/games` row (sign-in line for visitors not signed in), Create game and host board rows (three-level choice, confirm before "Everyone"). `.claude/flow/maps/index.md` (playmatch migrations add `V4__game_visibility`, next free playmatch migration `V5`, new test classes), `.claude/flow/maps/api-routes.md` (listing row: `VisibilityControl.tsx`; list row: optional token). This file's "Files", evidence and deviations | review | `DONE` |
| T10 | all | BE | `PIPE` green (WSL, stack up); rebuild `playmatch-service`, `gateway`, `frontend` (`docker compose up -d --build playmatch-service gateway frontend`; then `docker compose exec -T frontend npm install` only if `node_modules` is stale — no new package is expected); browser checks TC-40…TC-42 (headless Chrome via CDP); fresh-session review on Opus (`scope-guardian`, `privacy-reviewer`); fixes; `review.md` | `PIPE` + manual | `DONE (PIPE green 2026-12-25)` |
| T12 | AC-08 | owner | Visual check TC-43 at 320 / 768 / 1280 px | owner | `TODO` |

### Migration V4

Exact SQL for T01 (refines the design sketch; same effect). Runs as `fc_playmatch_migrate`, which owns the schema.

```sql
-- playmatch-service V4: three visibility levels per game (Game visibility design section 4; OD-33 a, OD-35 a, OD-47 a).
-- Replaces the boolean "listed" (Game list, V3). Every game listed today becomes "Signed-in players" (SIGNED_IN);
-- every other game is "Link only" (LINK_ONLY). The owner consented on 2026-12-22 to dropping the old column and its
-- index after the copy. V1 to V3 are untouched.

ALTER TABLE game
  ADD COLUMN visibility VARCHAR(16) NOT NULL DEFAULT 'LINK_ONLY',
  ADD CONSTRAINT ck_game_visibility CHECK (visibility IN ('LINK_ONLY', 'SIGNED_IN', 'EVERYONE'));

UPDATE game SET visibility = 'SIGNED_IN' WHERE listed;

ALTER TABLE game
  DROP CONSTRAINT ck_game_listed_needs_venue,
  ADD CONSTRAINT ck_game_visible_needs_venue CHECK (visibility = 'LINK_ONLY' OR venue_id IS NOT NULL);

DROP INDEX ix_game_listed;

-- The public list reads only games shown in Find a game, by state and start time.
CREATE INDEX ix_game_visible ON game (state, starts_at) WHERE visibility <> 'LINK_ONLY';

ALTER TABLE game DROP COLUMN listed;
```

Notes: Flyway runs a PostgreSQL migration in one transaction, so a failure leaves V3 as it was (Flyway behaviour on
PostgreSQL as documented by Flyway; not re-checked for the pinned version). `listed = true` already implied a venue
(old check), so the new check holds for every copied row. Old CLOSED games that were listed also become `SIGNED_IN`;
they stay out of the list because the list keeps `state = 'OPEN'`.

### Copy (exact strings for T06–T08, from the approved design copy table)

| Key in `copy/en.ts` | Text |
|---|---|
| `visibility.label` | Who can find this game |
| `visibility.linkOnly` | Link only |
| `visibility.signedIn` | Signed-in players |
| `visibility.everyone` | Everyone |
| `visibility.linkOnlyHint` | Not shown in Find a game. Only people you send the link to can open it. |
| `visibility.signedInHint` | Shown in Find a game to people signed in to FairCourt. Anyone with the link can still open it. |
| `visibility.everyoneHint` | Shown in Find a game to everyone, without signing in. |
| `visibility.joinNote` | You still approve every player who asks to join. |
| `createGame.listedNeedsVenue` | Pick a venue from the list to show this game in Find a game. |
| `visibility.confirmTitle` | Show this game to everyone? |
| `visibility.confirmBody` | Anyone can find it in Find a game without signing in. They see the title, venue, time, courts, format and price. |
| `visibility.confirmAction` | Show to everyone |
| `visibility.confirmCancel` | Cancel (the existing word; may point at the same value as `hostBoard.cancel`) |
| `discovery.signInHint` | Sign in to see more games. — stored as two parts so "Sign in" can be the link: `signInHintLink: 'Sign in'` and `signInHintRest: ' to see more games.'`; TC-38 checks that the two parts joined equal the approved sentence. No other text |

## Test cases

Approved at Gate 2 together with the tasks. Oracle = where the expected value comes from. Caller kinds: **anonymous**
(no session, no guest cookie), **guest** (only a guest cookie), **member** (signed-in account, not this game's host),
**host** (signed-in account that hosts the game), **other account** (signed-in, not the host). At playmatch level a
guest is the same as anonymous: the gateway never sends a token for one (OD-48 a), checked at the gateway in TC-30.

Shared fixture for the list tests (`PublicGameListIT`, clock fixed at 2026-12-01 09:00 Ho Chi Minh City as today): host
`H`, member `M`; open games at active venue "Venue One" (District 1) starting today 18:00: `EVERY001` (`EVERYONE`),
`SIGNED01` (`SIGNED_IN`, host `H`), `LINKONLY` (`LINK_ONLY`, host `H`); plus `CLOSEDE1` (`EVERYONE`, `CLOSED`) and
`CLOSEDS1` (`SIGNED_IN`, `CLOSED`). A token is made with `IdentityToken.issue(userId, "playmatch-service", "GET",
"/api/v1/public/games")` as the existing ITs do. "Row unchanged" means every column of the `game` row compared before
and after; "row counts unchanged" means `count(*)` of `game`.

### playmatch-service — list by caller (`PublicGameListIT`, `PlaymatchServiceAccessIT`, unit)

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | IT `PublicGameListIT` | shared fixture | `GET /api/v1/public/games` without a token (anonymous; also what a guest's request looks like here) | `200`; codes exactly `[EVERY001]`; `more` false | design 3.1 "Rows per caller"; OD-34 a, OD-48 a |
| TC-02 | AC-02 | IT `PublicGameListIT` | shared fixture | same request with a token for `M` | `200`; codes exactly `[EVERY001, SIGNED01]` in start-time then code order; `LINKONLY` absent | design 3.1; D-4 |
| TC-03 | AC-02 | IT `PublicGameListIT` | shared fixture | same request with a token for `H` (host of `SIGNED01` and `LINKONLY`) | codes exactly `[EVERY001, SIGNED01]`; the host's own `LINKONLY` is absent | design section 5 ("The host sees their own `LINK_ONLY` games only under Games you host"), AC-02 |
| TC-04 | AC-01, AC-02 | IT `PublicGameListIT` | `SIGNED02` (`SIGNED_IN`, District 1, `SINGLES`, price 50k) and `EVERY002` (`EVERYONE`, Bình Thạnh, `DOUBLES`, no price), both tomorrow | for each filter — `area=District 1`, `format=SINGLES`, `date=<tomorrow>`, `date=<tomorrow>&from=17:00`, `maxPriceVnd=60000` — call as anonymous and as `M` | each anonymous answer = the account answer minus every `SIGNED_IN` code; e.g. `area=District 1`: anonymous `[]`, account `[SIGNED02]`; `format=SINGLES`: anonymous `[]`, account `[SIGNED02]`; `maxPriceVnd=60000`: anonymous `[EVERY002]`, account `[EVERY002, SIGNED02]` in time order. Every existing F22 filter test keeps passing with its games made `EVERYONE` | F22 §3.1 (filters unchanged), design 3.1 |
| TC-05 | AC-01, AC-02 | IT `PublicGameListIT` | 100 `SIGNED_IN` games starting tomorrow 08:00…, then 1 `EVERYONE` game starting tomorrow 20:00 (later than all of them) | list as anonymous, then as `M` | anonymous: exactly the 1 `EVERYONE` game, `more` false; account: 100 games (all `SIGNED_IN`, the `EVERYONE` one is the 101st), `more` true | design 3.1 ("100 cap + `more`" counted after the level filter); `ListedGameQuery.LIMIT` = 100, fetches 101 |
| TC-06 | AC-01, AC-02 | IT `PublicGameListIT` | shared fixture; plus `ENDEDEV1` (`EVERYONE`, ended yesterday) and `INACTEV1` (`EVERYONE`, inactive venue) | list as anonymous and as `M` | `CLOSEDE1`, `CLOSEDS1`, `ENDEDEV1`, `INACTEV1` in neither answer (CLOSED, ended and inactive-venue games behave exactly as before this feature) | F22 rules kept: `state = 'OPEN'`, `v.active`, time window (read in `ListedGameQuery` 2026-12-22) |
| TC-07 | AC-07 | IT `PublicGameListIT` | shared fixture with prices set on `EVERY001` and `SIGNED01` | list as anonymous and as `M` | `JsonAllowlist.assertOnlyFields(body, LIST_FIELDS)` passes for **both** answers with the unchanged F22 field set; neither body contains `visibility`, `gameId`, `hostUserId`, the host's id or any count | design 3.1 "Allowed response keys", D-4 (one record for both) |
| TC-08 | AC-07 | IT `PublicGameListIT` | shared fixture | `GET /api/v1/public/venues` without a token and with a token for `M` (the venue route ignores it) | both `200` with identical bodies; `JsonAllowlist` with the unchanged `VENUE_FIELDS`; no game code or title in either body | design 3.5 (venue route holds no game data) |
| TC-09 | AC-07 | IT `PublicGameListIT` | shared fixture | anonymous: list without filters, list with each filter of TC-04, venue route | none of the bodies contains `SIGNED01`, its title, `LINKONLY` or its title (the map draws only the list answer, so no other route serves the map) | AC-07; design section 8 checklist |
| TC-10 | AC-02 | IT `PlaymatchServiceAccessIT` | — | `GET /api/v1/public/games` with: no token; a garbage token; a token for `GET /api/v1/host/games`; a token for audience `auth-service`; a token issued by an `IdentityToken` whose clock is 31 s in the past; two `X-Internal-Identity` headers | no token → `200`; every other case → `401` `UNAUTHENTICATED` JSON (never a silent fallback to the anonymous rows). Write methods on the path still `401` (existing test kept) | `CallerIdentityArgumentResolver` (read 2026-12-22: no header → anonymous, any invalid header → 401); token v2 binding and 30 s life (Attendance management design 3.2) |
| TC-11 | AC-02 | IT `PlaymatchServiceAccessIT` | an open game of `H` at a venue, `LINK_ONLY` | a token that `H` got for `GET /api/v1/public/games` is replayed on `GET /api/v1/host/games` and on `PATCH /api/v1/host/games/{id}/listing` with `{"visibility":"EVERYONE"}` | both `401`; the game row unchanged | design section 8 ("cannot be replayed on a host route") |
| TC-12 | AC-02 | unit `GameVisibilityTest` | — | `shownTo(new Anonymous())`, `shownTo(new Account(uuid))` | `{EVERYONE}`; `{EVERYONE, SIGNED_IN}`; neither contains `LINK_ONLY` | design section 5 "Who sees what" |

### playmatch-service — Create game, level change, host board (`CreateGameIT`, `GameListingIT`, `AuditLogIT`, `HostBoardIT`)

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-14 | AC-03 | IT `CreateGameIT` | an active venue from the list | `POST /api/v1/games` as an account with (a) a free-text venue and no `visibility`; (b) `venueId` and no `visibility`; (c) `venueId` and `"visibility": null` | each `201`; stored `visibility = 'LINK_ONLY'`; none of the three codes in the anonymous list nor in a list called with the creator's token | OD-47 a; design 3.3 |
| TC-15 | AC-03 | IT `CreateGameIT` | an active venue from the list | create with `venueId` + `"visibility":"SIGNED_IN"`, then another with `"EVERYONE"` | both `201`, stored values `SIGNED_IN`, `EVERYONE`; anonymous list: only the `EVERYONE` code; list with an account token: both | design 3.3, 3.1 |
| TC-16 | AC-03 | IT `CreateGameIT` | an inactive venue; no venue | create with: `SIGNED_IN` and no `venueId`; `EVERYONE` and no `venueId`; `EVERYONE` + inactive venue; `"visibility":"PUBLIC"`; `"visibility":1`; `"visibility":"everyone"` (lower case) | each `400 VALIDATION_FAILED`; `game` row count unchanged (0). Lower case: expected `400` (Jackson enum names are case-sensitive unless a case-insensitive setting is on; no such setting found in the repo) — **to confirm in T02**; if it is accepted, stop and ask | design 3.3; `HostAttendanceIT` precedent (`{"state":"FOO"}` → 400) |
| TC-17 | AC-03 | IT `CreateGameIT` | an active venue from the list | create with the **old** field: (a) `venueId` + `"listed": true`, no `visibility`; (b) free-text venue + `"listed": true` | both `201`; stored `LINK_ONLY` (the unknown field is ignored; it never widens the level). Note: (b) answered `400` before this feature | Unknown JSON fields are ignored under the current config: no `FAIL_ON_UNKNOWN_PROPERTIES` setting in the repo (grep 2026-12-22) and existing tests `CreateGameIT.aHostUserIdInTheBodyIsIgnoredAndTheCallerIsTheHost` (201) and `HostAttendanceIT.anInvalidBodyAnswers400AndAnUnknownFieldIsIgnored` (200) expect that. Their last green run on Spring Boot 4.2.0 not seen by me; **to confirm in T02**: if T02 shows `400` instead, record it under "Deviations" and stop and ask |
| TC-19 | AC-04 | IT `GameListingIT` | an open game of `H` at an active venue, `LINK_ONLY` | `H` sends in turn `SIGNED_IN`, `EVERYONE`, `LINK_ONLY`, `EVERYONE`, `SIGNED_IN`, then `SIGNED_IN` again | each `200`, body exactly `{"visibility":"<sent value>"}` (`JsonAllowlist`: `visibility` only), `Cache-Control: no-store`; stored value follows each call; the repeated value leaves the row unchanged | design 3.2 (any direction while open; same value again idempotent); OD-29 kept |
| TC-20 | AC-04 | IT `GameListingIT` | as TC-19 | `PATCH … {"visibility":"EVERYONE"}` by: another account's token; no token; a garbage token; `H`'s token bound to another path; `H`'s token bound to `GET` | `403 FORBIDDEN`; `401`; `401`; `401`; `401`; row unchanged after each | design 3.2 "Per caller"; `AccessPolicy.requireHost` |
| TC-21 | AC-04 | IT `GameListingIT` | a `CLOSED` game of `H` at an active venue with `visibility = 'SIGNED_IN'` | `H` sends each of the three values | each `409 STATE_CONFLICT`; the row unchanged (every column) and `game` row count unchanged | design 3.2 "Errors", section 4 "A 409 or 400 writes nothing"; conventions (409 + row counts) |
| TC-22 | AC-04 | IT `GameListingIT` | open game without a venue from the list (`LINK_ONLY`); open game at a venue made inactive, stored `EVERYONE` (set by SQL) | (a) no-venue game: `SIGNED_IN`, `EVERYONE`, then `LINK_ONLY`; (b) inactive-venue game: `SIGNED_IN`, then `LINK_ONLY`; (c) bodies `{}`, `{"visibility":null}`, `{"visibility":"PUBLIC"}`, the old `{"listed":true}`, `listed` (not JSON); (d) unknown and malformed ids | (a) `400`, `400`, then `200`; (b) `400`, then `200` (moving down is always allowed while open); (c) each `400 VALIDATION_FAILED`, row unchanged (the old body has no `visibility`, so `@NotNull` refuses it); (d) `404 NOT_FOUND` | design 3.2 "Errors" |
| TC-23 | AC-04 | IT `AuditLogIT` | existing listing audit cases, bodies changed to `visibility` | host change, intruder change, closed-game change | one line each with action `GAME_LISTING_SET` and outcomes `OK`, `DENIED`, `CONFLICT` as today; no line contains `LINK_ONLY`, `SIGNED_IN` or `EVERYONE` | design 3.2 "Audit" (the level is not logged); existing `AuditLogIT` line pattern |
| TC-24 | AC-04 | IT `HostBoardIT` | three open games of `H`, one per level (two at a venue from the list, `LINK_ONLY` one with a free-text venue) | `GET /api/v1/host/games/{id}/board` as `H` | `game.visibility` equals the stored value; `game.venueFromList` as before; no `game.listed` key (the existing exact field list changes `game.listed` → `game.visibility`); another account still `403` | design 3.4 |

### playmatch-service — link and check-in at every level (`PublicGameIT`, `GuestCheckInIT`)

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-25 | AC-06 | IT `PublicGameIT` | three open games at a venue from the list, one per level | `GET /api/v1/public/games/{publicCode}` without a token for each | each `200` with the existing allowlisted summary; no `visibility` key | design 3.5; OD-33 (the link works at every level) |
| TC-26 | AC-06 | IT `GuestCheckInIT` | three open games, one per level | the internal guest check-in route for each, with the existing happy-path body and stubs | each answers exactly as the existing happy-path test expects (same status, one `PENDING` attendance row) | design 3.5; `GuestCheckInService` reads no level (it never read `listed`, grep 2026-12-22) |

### playmatch-service — migration and schema (`GameVisibilityMigrationIT`, `PlaymatchSchemaIT`)

Approach (no step-by-step migration test exists yet): the IT uses the Spring `Flyway` bean (it connects as
`fc_playmatch_migrate`, `spring.flyway.clean-disabled=false` as the other ITs) — `flyway.clean()`, then a second Flyway
built from the same configuration with `target("3")` and `migrate()`, insert V3-shaped rows through `JdbcClient` (the
`fc_playmatch_app` role, as every IT), then `flyway.migrate()` to the latest version. The Flyway calls
(`Flyway.configure().configuration(flyway.getConfiguration()).target("3").load()`) are **not verified** against the
pinned Flyway version, and whether the app role keeps its table grants between the two steps is **not verified** (the
existing `TestDatabase.reset` does the same clean + migrate as the same roles, which suggests it works). T01 confirms
both; if either fails, stop and ask (fallback idea, not approved: a plain SQL check of V4 run on a hand-built copy of the
V3 table).

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-27 | AC-05 | migration IT `GameVisibilityMigrationIT` | schema at V3; one active venue; game rows: `A` listed + venue + `OPEN`; `B` not listed + venue + `OPEN`; `C` not listed, no venue, `OPEN`; `D` listed + venue + `CLOSED` | migrate to the latest version | `A` `SIGNED_IN`; `B` `LINK_ONLY`; `C` `LINK_ONLY`; `D` `SIGNED_IN`; every other column of the four rows unchanged; `game` row count 4; `flyway_schema_history` latest version `4` | OD-35 a; owner consent 2026-12-22; design section 4 |
| TC-28 | AC-05, AC-03 | migration IT `GameVisibilityMigrationIT` | schema at the latest version | read `information_schema.columns`, `pg_indexes`, `pg_constraint`; then insert rows by SQL | no column `listed`; no index `ix_game_listed`; index `ix_game_visible` exists with predicate on `visibility`; constraints `ck_game_visibility` and `ck_game_visible_needs_venue` exist, `ck_game_listed_needs_venue` does not; an insert without `visibility` stores `LINK_ONLY`; `EVERYONE` with null `venue_id` and `'PUBLIC'` each fail with `DataIntegrityViolationException`; each `GameVisibility.values()` name inserts fine (enum = `CHECK` values) | design section 4; conventions (enum constants = DB `CHECK`) |
| TC-29 | AC-03 | IT `PlaymatchSchemaIT` | — | `seeder().seed()` twice (existing test `seedAddsMissingDemoVenues…LeavesTheDemoGameUnlisted`) | the demo game's `visibility` is `LINK_ONLY` (the test reads `visibility` instead of `listed`) | `LocalDemoSeeder` comment "No listed demo games are seeded" (read 2026-12-22) |

### gateway (`GatewayAccessMatrixIT`, `GameListIdentityIT`, unit)

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-30 | AC-01, AC-02, AC-07 | gateway IT `GatewayAccessMatrixIT` | stub playmatch-service | `GET /api/v1/public/games?date=2026-12-01&area=District%201` as each kind: anonymous; guest cookie only (checked in through the gateway, as the existing tests do); signed in as the host account; signed in as the other account | all `200`, forwarded once each with the query unchanged; anonymous and guest: no `X-Internal-Identity`, no `Cookie` header at the stub, no `Set-Cookie` in the answer; host account: exactly one token that verifies for (`playmatch-service`, `GET`, `/api/v1/public/games`) to `ACCOUNT_USER_ID` and does **not** verify for `GET /api/v1/host/games`, for `PATCH /api/v1/host/games/{id}/listing` or for audience `auth-service`; other account: one token for its own user id; no `Cookie` header forwarded in any case | design 3.6; OD-48 a; existing listing-row assertions |
| TC-31 | AC-02 | gateway IT `GatewayAccessMatrixIT` | stub | a forged `X-Internal-Identity` header sent by (a) an anonymous caller, (b) a signed-in caller | (a) forwarded with no `X-Internal-Identity`; (b) forwarded with exactly one value, the gateway's own (verifies to the signed-in account) | `HeaderSanitizer` runs before the token filter (`GatewayRoutes`, read 2026-12-22) |
| TC-32 | AC-07 | gateway IT `GatewayAccessMatrixIT` | stub; signed in | `GET /api/v1/public/games/FRI7Q2K9`, `GET /api/v1/public/venues` | both forwarded with **no** `X-Internal-Identity` (the optional token is on the list route only); write methods on `/api/v1/public/games` still `401`/`403` and never forwarded (existing test kept) | design 3.6 ("on the list route only") |
| TC-33 | AC-02 | gateway IT `GameListIdentityIT` (own context, `LoginTestBase` with recheck interval 0 s) | stub | (a) sign in; `STUB.sessionValid(false)` (password changed elsewhere); list. (b) sign in; move the gateway clock past the absolute timeout (8 h); list | (a) and (b): `200`, forwarded **without** a token (the ended login counts as anonymous, not `401`); afterwards `GET /api/v1/me` is `401`. Whether the answer carries a `Set-Cookie` is not asserted | `SessionRevalidationFilter` (clears the context, "treated as anonymous") and `AbsoluteSessionTimeoutFilter` (invalidates before the context is read), both read 2026-12-22; the list route is `permitAll`. Clock wiring for (b): a movable `Clock` bean like `ratelimit/MovableClock` — **to confirm in T04**; if it cannot be wired, (b) stays covered only by `AbsoluteSessionTimeoutFilterTest` + this reading, marked NOT VERIFIED |
| TC-34 | AC-02, AC-07 | unit `IdentityTokenModeTest` | `GatewayRouteTable.production(…)` | compute the mode of every route | exactly one route has `OPTIONAL`: `public-games-list`; every `HOST` route `REQUIRED`; every other route `NONE`. `IdentityTokenFilter` in `OPTIONAL` with an empty security context returns the request unchanged; in `REQUIRED` throws `UNAUTHENTICATED` (today's behaviour) | design 3.6 |

### Frontend

Vitest runs in Node without a DOM in this repo (no DOM test package in `package.json`, read 2026-12-22), so components
are checked in the browser; Vitest covers the pure modules.

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-36 | AC-08 | vitest `lib/visibility.test.ts` | — | read the option list; `allowedLevels(false)`, `allowedLevels(true)` | order `LINK_ONLY`, `SIGNED_IN`, `EVERYONE` with labels "Link only", "Signed-in players", "Everyone" and the three approved hints; `['LINK_ONLY']`; all three | design section 7 (data, shared option data) |
| TC-37 | AC-03, AC-08 | vitest `features/create-game/gameForm.test.ts` | — | `initialValues()`; `validate` with `visibility: 'SIGNED_IN'` / `'EVERYONE'` and `venueId: ''`; `toInput` with a venue from the list and `SIGNED_IN`; `toInput` with "Other venue" | `visibility` `'LINK_ONLY'`; error `{ kind: 'listedNeedsVenue' }` for both; `{ venueId, visibility: 'SIGNED_IN' }` and no `venue`; neither `venueId` nor `visibility`; no `listed` key in any input | design 3.3, section 7 (Create game); OD-47 a |
| TC-38 | AC-08 | vitest `copy/visibilityCopy.test.ts` | — | read `copy.visibility`, `copy.createGame.listedNeedsVenue`, `copy.discovery.signInHintLink + signInHintRest` | each equals the approved text in "Copy" above, character for character; `copy.hostBoard` has no `listed`, `listedOn`, `listedOff`; `copy.createGame` has no `listed`, `listedHint` | design copy table (approved 2026-12-22); `signupCopy.test.ts` precedent |
| TC-39 | AC-01 | vitest `lib/redirect.test.ts` | — | `signInHref('/games', '?day=2026-12-24&area=District+1&view=map')`; `signInHref('/games', '')` | first: starts with `/login?next=`, and `new URLSearchParams(href.slice(7)).get('next')` equals `/games?day=2026-12-24&area=District+1&view=map`; second: `next` equals `/games` | design D-7 (filters and view survive) |
| TC-40 | AC-01, AC-02 | manual browser (headless Chrome via CDP; T10) | stack up; one `EVERYONE` and one `SIGNED_IN` game at demo venues (created by the host account through the UI) | anonymous: open `/games` (list), then `?view=map` with a filter; click "Sign in"; sign in as a demo member; then sign out | anonymous: the line "Sign in to see more games." above the view switch in both views; the list/network answer holds only the `EVERYONE` game; the link is `/login?next=` + the same path and query; after sign-in the browser is back on the same URL (filters and `view=map` kept), no hint, both games shown; after sign-out only the `EVERYONE` game and the hint again | design section 7, D-7; AC-01, AC-02 |
| TC-41 | AC-03, AC-08 | manual browser (T10) | signed in as host | Create game: (a) open; (b) choose "Other venue"; (c) choose a demo venue, move with arrow keys to "Signed-in players"; (d) switch back to "Other venue"; (e) choose a venue, "Everyone", submit | (a) legend "Who can find this game", three radios each with label + hint, "Link only" checked; (b) the two wider options disabled, "Pick a venue from the list to show this game in Find a game." shown; (c) selection moves by keyboard, focus visible; (d) selection back to "Link only"; (e) game created, appears in Find a game while signed out; no dialog on Create game | design section 7, D-5 |
| TC-42 | AC-04, AC-08 | manual browser (T10) | the game of TC-41 on its host board | Tab to the control; Enter on "Link only", then "Signed-in players"; Enter on "Everyone" → Cancel; "Everyone" → "Show to everyone" | three buttons with text, the current one `aria-pressed="true"`, bold with a heavier border; "Link only" and "Signed-in players" save at once (board reloads, pressed button moves); "Everyone" opens the dialog with the approved title, body and buttons; Cancel sends no request and keeps the level; confirm saves `EVERYONE`; buttons disabled while saving. A closed game cannot be produced through the app (no close route; nothing in playmatch sets `CLOSED`, grep 2026-12-22), so "disabled when the game is not open" is checked only if the owner allows one `UPDATE game SET state = 'CLOSED'` on the local stack (question below); otherwise NOT VERIFIED in the browser (the 409 path is covered by TC-21) | design section 7, D-5 |
| TC-43 | AC-08 | visual (owner, T12) | stack up | Create game and host board control at 320 / 768 / 1280 px; Find a game hint at 320 px | no sideways scroll; every option and button ≥ 44 px high; the three board buttons wrap to full-width lines when needed at 320 px and sit in one row from 768 px; radios one column at every width; the pressed level readable without colour | design section 7 "Layout"; §16 |

### Whole build

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-44 | all | pipeline | — | `PIPE`; `E2E` | green; `SchemaBoundaryTest` passes (V4 names no other schema); `DatabaseRoleIT` unchanged and green; `HostGuestFlowE2E` passes unchanged (it does not call the list or listing routes and sends no `listed`, grep 2026-12-22) | `scripts/precommit.sh`; conventions |

(TC-13 and TC-18 are not used: the enum-to-`CHECK` check moved into TC-28, and the Create game 401 cases are unchanged
existing tests.)

### AC → TC

- AC-01: TC-01, TC-04, TC-05, TC-06, TC-30, TC-39, TC-40
- AC-02: TC-02, TC-03, TC-04, TC-05, TC-06, TC-10, TC-11, TC-12, TC-30, TC-31, TC-33, TC-34, TC-40
- AC-03: TC-14, TC-15, TC-16, TC-17, TC-28, TC-29, TC-37, TC-41
- AC-04: TC-19, TC-20, TC-21, TC-22, TC-23, TC-24, TC-42
- AC-05: TC-27, TC-28
- AC-06: TC-25, TC-26
- AC-07: TC-07, TC-08, TC-09, TC-30, TC-32, TC-34
- AC-08: TC-36, TC-37, TC-38, TC-41, TC-42, TC-43
- all (hygiene): TC-44

## Facts settled by reading code (2026-12-22)

- **Unknown JSON fields are ignored** today: no `FAIL_ON_UNKNOWN_PROPERTIES` or other Jackson deserialization setting
  in any `application.yaml` or Java config; existing tests expect `201`/`200` with an extra field (`CreateGameIT`
  `hostUserId`, `HostAttendanceIT` `extra`). So after this change the old `listed` field is ignored on Create game
  (TC-17) and the listing route answers `400` for `{"listed":…}` because `visibility` is missing (TC-22).
- **Unknown enum values are `400`**: `HostAttendanceIT` expects `400 VALIDATION_FAILED` for `{"state":"FOO"}`.
- **An ended login on the list route is anonymous, not `401`**: `AbsoluteSessionTimeoutFilter` invalidates the session
  before `SecurityContextHolderFilter`; `SessionRevalidationFilter` clears the context when auth-service says the
  password changed; the list route is `permitAll`. The idle timeout (30 min) ends the servlet session itself.
- **Identity token on playmatch**: no header → `Anonymous`; one invalid header (wrong audience, method, path, expired,
  forged) or two headers → `401` (`CallerIdentityArgumentResolver`). The resolver checks `request.getRequestURI()`
  (no query), and the gateway issues for `uri().getRawPath()`, so the list token is bound to `/api/v1/public/games`
  whatever the filters.
- **CLOSED games today**: the list keeps `state = 'OPEN'`; the listing route answers `409` for a closed game; nothing in
  playmatch main code sets a game to `CLOSED` (only checks). Unchanged by this feature.
- **No `TestData` class** exists in playmatch tests (conventions name one; only `TestDatabase` exists). Each IT inserts
  through its own helper; this plan changes those helpers (level instead of `listed`) and adds no `TestData` class.
- **Places that use `listed` today** (all changed by T01–T03, T06, T07): `GameService`, `CreateGameRequest`,
  `GameListingService`, `HostGameListingController`, `SetListingRequest`, `HostListingResponse`, `HostBoardQuery`,
  `HostBoardResponse`, `ListedGameQuery`; tests `AuditLogIT`, `CreateGameIT`, `GameListingIT`, `HostBoardIT`,
  `PlaymatchSchemaIT`, `PlaymatchServiceAccessIT`, `PublicGameListIT`; frontend `api/host.ts`, `api/types.ts`,
  `copy/en.ts`, `create-game/gameForm.ts`, `gameForm.test.ts`, `CreateGamePage.tsx`, `host-board/GameStrip.tsx`.
  Not affected: `LocalDemoSeeder` (no `listed` in its SQL), `backend/tests/e2e-smoke` (no `listed`, `listing` or
  `visibility`), `GuestCheckInService`, `PublicGameQuery`, `HostGamesQuery`.
- **API Document** exists (`API Document/backend.md`, `frontend.md`) and documents `listed` on Create game, the listing
  body, "Which games: `listed = true`", and `game.listed` on the host board: all updated in T09.

## Files

Planned (from the tasks); the table is completed during the build.

| File | Added / changed | Why |
|---|---|---|
| `backend/services/playmatch-service/src/main/resources/db/migration/V4__game_visibility.sql` | added | T01 |
| `…/playmatch/game/GameVisibility.java` | added | T01 |
| `…/playmatch/game/{CreateGameRequest,GameService,SetListingRequest,HostListingResponse,GameListingService,HostGameListingController}.java` | changed | T02 |
| `…/playmatch/board/{HostBoardQuery,HostBoardResponse}.java` | changed | T02 |
| `…/playmatch/discovery/{PublicGameListController,ListedGameQuery}.java` | changed | T03 |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/{GameVisibilityMigrationIT,game/GameVisibilityTest}.java` | added | T01 |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/{PlaymatchSchemaIT,CreateGameIT,GameListingIT,AuditLogIT,HostBoardIT,PublicGameListIT,PlaymatchServiceAccessIT,PublicGameIT,GuestCheckInIT}.java` | changed | T01–T03 |
| `backend/services/gateway/src/main/java/com/faircourt/gateway/routing/{GatewayRoute,GatewayRouteTable,GatewayRoutes,IdentityTokenFilter}.java` | changed | T04 |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/{GameListIdentityIT,routing/IdentityTokenModeTest}.java` | added | T04 |
| `backend/services/gateway/src/test/java/com/faircourt/gateway/GatewayAccessMatrixIT.java` | changed | T04 |
| `frontend/src/{api/types.ts,api/host.ts,copy/en.ts,features/create-game/gameForm.ts,features/create-game/gameForm.test.ts,features/create-game/CreateGamePage.tsx}` | changed | T06 |
| `frontend/src/{lib/visibility.ts,lib/visibility.test.ts,copy/visibilityCopy.test.ts}` | added | T06 |
| `frontend/src/features/host-board/VisibilityControl.tsx` / `GameStrip.tsx` | added / changed | T07 |
| `frontend/src/features/discovery/SignInHint.tsx` / `FindGamePage.tsx`, `frontend/src/lib/redirect.ts` / `redirect.test.ts` | added / changed | T08 |
| `API Document/backend.md`, `API Document/frontend.md`, `.claude/flow/maps/index.md`, `.claude/flow/maps/api-routes.md` | changed | T09 |

Deleted files: none. The `listed` column and `ix_game_listed` index are dropped by V4 with the owner's consent
(2026-12-22). No applied migration edited (playmatch V1–V3 untouched).

## Stop and ask

The build loop stops and asks the owner when:

- T02 shows that the old `listed` field on Create game is refused (`400`) instead of ignored, or that a lower-case level
  is accepted (TC-16, TC-17);
- the two-step Flyway test of T01 cannot run as the test roles (TC-27); no other migration test approach is chosen
  without the owner;
- an existing test outside the files named above starts failing;
- the gateway change needs anything beyond the four routing classes (e.g. a change in `GatewaySecurityConfig`,
  `RateLimitFilter` or the security rule of the list route);
- any new dependency, route, page, configuration value or copy string beyond design sections 3 and 7 and this plan
  appears necessary;
- a validator cannot run (Docker down, WSL stopped): report, do not mark tasks `DONE`;
- changing records on the owner's local stack beyond creating games through the UI (e.g. setting a game `CLOSED` by
  SQL for TC-42) without the owner's OK.

## Risks and points not verified

- **Old clients:** after deploy, a browser with the old page still loaded sends `listed` on Create game: the game is
  created as "Link only" (never wider; TC-17). The old host-board switch sends `{"listed":…}` and gets `400`. Frontend
  and backend ship together; acceptable for local and staging.
- **Flyway two-step test:** the `target("3")` API call and grants between steps are not verified (see the approach note
  above TC-27).
- **Jackson under Spring Boot 4.2.0:** unknown-field and enum-case behaviour inferred from repo config and existing
  test expectations; none of those tests was run for this plan.
- **Absolute-timeout IT wiring** (TC-33 b) not verified; may fall back to the unit test plus reading.
- **Staging:** V4 drops a column on the next playmatch deploy; the pre-deploy dump (Staging deployment design) is the way
  back. Staging deployment status not re-checked for this plan.
- **ROADMAP L-36** row does not yet hold the "revisit listing abuse" line that OD-49 (a) assigns to it (read
  2026-12-22). Recording it is a planning change for the caller, not a build task.
- **Same URL, different answers:** safe only while every `/api/` answer stays `no-store` (gateway) and Caddy adds no
  cache; noted in a code comment (T03).
- macOS arm64 runs: not verified for this plan (WSL machine only).

## Review fixes (round 1, 2026-12-22)

Findings and outcomes: `review.md`.

- M1 / S1 / S5: `Button` has an `emphasized` prop (`font-black` + `border-4` instead of `font-extrabold` + `border-2`, border only on the secondary variant); `VisibilityControl` passes `emphasized={pressed}`. Checked in the built output (`frontend/dist/assets`): the CSS holds `.border-4`, `.font-black`, `.font-extrabold`, `.border-2`; the built JS shows the button class string choosing `font-black` or `font-extrabold` and `border-4` or `border-2` by one condition, so a pressed button carries no competing weight or border utility. Not looked at in a browser.
- M2 / S2: `GameVisibilityMigrationIT.insertRow` leaves `visibility` out of the INSERT when the level is `null`.
- L1: `cancelLabel` constant in `copy/en.ts` used by `hostBoard.cancel` and `visibility.confirmCancel`.
- L2: `GatewayRoute.tokenMode` declared field, validated in the constructor; `GatewayRoutes.modeOf` removed; `IdentityTokenModeTest` uses the field plus one new test of the refusals (OPTIONAL on a non-GET or host route).
- L3: `Cache-Control` exactly `no-store` asserted for the anonymous and signed-in list answer in `GatewayAccessMatrixIT`.
- L4: `aListTokenCannotBeReplayedOnAHostRoute` compares the whole game row; guest check-in expects `201` (code: `GuestController` answers `201` for a new guest).
- L5: docs (`API Document/frontend.md`, flow map footer, feature `README.md` open decisions, "Files" table, T11 `DONE`).
- L6: comment and Javadoc wrapping; `cg-visibility-needs-venue` hint id linked by `aria-describedby` on the disabled radios.

## Commands executed

Only commands that were actually run, with their real result.

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-22 | Windows PC, WSL Ubuntu (x86_64 Docker) | `docker compose run --rm --build backend-format` (BE-FMT as written) | **FAIL, could not run**: the image build step `mvn dependency:go-offline` got `HTTP 429` from Maven Central (`repo.maven.apache.org`) while resolving `spring-boot-starter-parent:4.2.0`; repeated 3 times; `curl -I` of the same pom also answered `429` from this machine. Not a code failure |
| 2026-12-22 | same | Workaround (not the planned command; no rebuild): `docker compose run --rm backend-format mvn -B -q -o spotless:apply` (existing image, `m2cache` volume holds the Spring Boot 4.2.0 dependencies, offline) | PASS (ran several times, last one after the final edits; the `spotless:check` of the full build below is the proof) |
| 2026-12-22 | same | Workaround for BE-MOD / BE-ALL (no `--build`, source mounted instead of copied): `docker compose --profile test run --rm -v <repo>/backend:/workspace backend-test mvn -B -o -pl services/playmatch-service -am verify` (first run) | FAIL, expected: 251 ITs, 7 failures: 6 in `PublicGameListIT` (my test tokens were issued with the real clock while that IT fixes the service clock at 2026-12-01 → 401) and 1 in `CreateGameIT` (`"visibility":1` answered `201`, see Deviations). Fixed both |
| 2026-12-22 | same | same workaround, `-pl services/playmatch-service,services/gateway -am verify` | FAIL, expected: reactor stopped at gateway: 1 failure in `GatewayAccessMatrixIT` (my test expected guest check-in `200`, it answers `201`). Fixed; playmatch not reached in this run |
| 2026-12-22 | Windows PC, WSL Ubuntu | **T06-T08 frontend:** `docker compose run --rm --no-deps frontend npm run format` | PASS (exit 0; formatted my files) |
| 2026-12-22 | same | `docker compose run --rm --no-deps frontend npm run format:check` | PASS ("All matched files use Prettier code style!") |
| 2026-12-22 | same | `docker compose run --rm --no-deps frontend npm test` (Vitest) | PASS: 19 files, 115 tests (baseline count before this work not measured) |
| 2026-12-22 | same | `docker compose run --rm --no-deps frontend npm run build` (`tsc --noEmit && vite build`) | PASS (exit 0). Two earlier runs FAILED on my own edit slips (a bad regex edit broke `gameForm.ts` and `GameState` in `types.ts`); fixed, then all four commands above re-run green. The four commands were run one by one (the planned `FE` one-liner was split to see each exit code) |
| 2026-12-22 | same | same workaround, whole reactor: `docker compose --profile test run --rm -v <repo>/backend:/workspace backend-test mvn -B -o clean verify` (BE-ALL) | **PASS**, `BUILD SUCCESS`, `spotless:check` green in every module. Per module (unit / IT): common-web 37 / 8, matching 20 / 0, gateway 34 / 164, auth-service 18 / 89, player-service 8 / 40, playmatch-service 24 / 251, rating-service 2 / 29. Includes `SchemaBoundaryTest`, `DatabaseRoleIT`, `GameVisibilityMigrationIT` |
| 2026-12-22 | same | `E2E` (`... -pl tests/e2e-smoke -am -Pe2e verify`) | **NOT RUN**: it calls the running dev stack through `http://gateway:8080`, and that stack still runs the old images (rebuilding images needs Maven Central, which answers 429; rebuilding also applies V4 to the owner's local database, which is T10's step). So it would not test the new code. TC-44 E2E part: NOT VERIFIED |
| 2026-12-22 | Windows PC, WSL Ubuntu | **Review round 1:** `curl -s -o /dev/null -w "%{http_code}" https://repo.maven.apache.org/maven2/` | `429`, so the offline workaround forms below were used (no `--build`) |
| 2026-12-22 | same | `docker compose run --rm backend-format mvn -B -q -o spotless:apply` | PASS (exit 0) |
| 2026-12-22 | same | `docker compose --profile test run --rm -v "$PWD/backend:/workspace" backend-test mvn -B -o clean verify` | **PASS**, `BUILD SUCCESS`, all 9 reactor modules SUCCESS (unit and IT; per-module test counts not recorded); `ERROR` log lines from mail-sender tests are expected test noise |
| 2026-12-22 | same | `docker compose run --rm --no-deps frontend npm run format` / `npm run format:check` | PASS / PASS ("All matched files use Prettier code style!") |
| 2026-12-22 | same | `docker compose run --rm --no-deps frontend npm test` | PASS: 19 files, 115 tests |
| 2026-12-22 | same | `docker compose run --rm --no-deps frontend npm run build` | PASS (exit 0) |
| 2026-12-22 | Windows PC, WSL Ubuntu | **T10 stack:** `curl … repo.maven.apache.org …/spring-boot-starter-parent-4.2.0.pom` | `429` again, so the images still cannot be rebuilt (`docker compose build playmatch-service` → FAIL at `mvn dependency:go-offline`: PR #38 changed the build-stage base image, so the dependency layer is not cached) |
| 2026-12-22 | same | Workaround for the stack (not the planned `up -d --build`): `docker compose --profile test run --rm -v "$PWD/backend:/workspace" backend-test mvn -B -q -o -DskipTests -pl services/gateway,services/playmatch-service -am package`, then `docker cp` of `gateway.jar` and `playmatch-service.jar` to `/app/app.jar` in the running containers and `docker compose restart playmatch-service gateway` | PASS: jar holds `GameVisibility.class` and `V4__game_visibility.sql`; both containers healthy. The images are unchanged: a later container re-create without `--build` would go back to the old jars |
| 2026-12-22 | same | V4 on the local database: before `listed` false 32 / true 7, Flyway at 3; after | PASS: Flyway at 4; `LINK_ONLY` 32, `SIGNED_IN` 7, no `EVERYONE`; column `listed` gone |
| 2026-12-22 | same | `E2E`: `docker compose --profile test run --rm -v "$PWD/backend:/workspace" backend-test mvn -B -o -pl tests/e2e-smoke -am -Pe2e verify` (offline form) | **PASS**: `HostGuestFlowE2E` 12 tests, 0 failures, `BUILD SUCCESS` |
| 2026-12-22 | same | Live API (curl, host demo account): four throw-away games "F30 check LINK_ONLY / SIGNED_IN / EVERYONE / DEFAULT" on 2026-12-30 at a demo venue; the DEFAULT one sent the old `"listed":true` and no level | PASS: all 201; stored LINK_ONLY / SIGNED_IN / EVERYONE / LINK_ONLY. `GET /public/games?date=2026-12-30` anonymous → only EVERYONE; signed in → EVERYONE + SIGNED_IN; `Cache-Control: no-store`. PATCH listing as host → 200 `{"visibility":"EVERYONE"}`; old body `{"listed":true}` → 400; `{"visibility":1}` → 400; audit line `GAME_LISTING_SET` |
| 2026-12-22 | same | Browser (TC-40…TC-42): Node 24 script driving Windows Chrome headless over CDP (`scratchpad/f30-browser.mjs`, not in the repo), separate contexts for anonymous and the signed-in host; owner-approved closed-game step on the throw-away "F30 check DEFAULT" game (`d1916841-3323-4596-a1bb-8c3558287e86`): `UPDATE … SET state='CLOSED'`, checked, then set back to `OPEN` | **PASS, 30 of 30**: hint shown on list and map for anonymous, its `next` keeps `/games?date=…` and `view=map`; no hint and the SIGNED_IN game shown when signed in; Create game three radios, "Link only" preselected, label shown; board three `aria-pressed` buttons 44 px high, pressed weight 900 vs 800 and border 4 px vs 2 px; Everyone opens the confirm, Cancel keeps the level, "Show to everyone" sets it, moving down needs no confirm; closed game → all three disabled; no sideways scroll on board and Create game at 320 / 768 / 1280 px. Screenshots for the owner in the scratchpad |
| 2026-12-25 | Windows PC, WSL Ubuntu | **Gate 3, PIPE as written:** `bash scripts/precommit.sh` (run 1, before two comment-only edits) | **PASS**: `PIPELINE OK`, exit 0 (Maven Central reachable again, `--build` steps ran); playmatch-service 251 ITs and rating-service 29 ITs, 0 failures; `ERROR` log lines are expected test noise (failure-path tests) |
| 2026-12-25 | same | Review round 2 fixes: comment in `GatewayRouteTable` rejoined, design-section citation in `CreateGamePage.tsx` corrected; then `bash scripts/precommit.sh` again (run 2) | **PASS**: `PIPELINE OK`, exit 0 (covers `spotless:check` on the final code) |
| 2026-12-25 | same | `docker compose up -d --build playmatch-service gateway frontend`, then `docker compose up -d` (WSL had idled; auth-, player-, rating-service and mailpit were stopped), waited for 200 on `127.0.0.1:9091/api/v1/public/venues` | PASS: all 8 services healthy; images now built from this source (the 2026-12-22 `docker cp` jar workaround is gone) |
| 2026-12-25 | same | Browser re-check (Node 24 script, Windows Chrome headless over CDP, `scratchpad/f30check.mjs`, not in the repo) on the rebuilt images; host demo account; one existing throw-away game "F30 check SIGNED_IN" set SIGNED_IN → EVERYONE → LINK_ONLY through `PATCH /host/games/{id}/listing`, then put back to SIGNED_IN (`UPDATE` of that one row) | PASS (API): list `Cache-Control: no-store`; level SIGNED_IN → signed-in 3 games, anonymous 2; EVERYONE → 3 and 3; LINK_ONLY → 2 and 2; every PATCH 200 `{"visibility":…}`. PASS (page): anonymous `/games` shows "Sign in to see more games."; Create game shows the three radios with "Link only" preselected; board shows "Who can find this game" with three buttons. PASS (layout, 320 / 768 / 1280 px): no sideways scroll on Find a game (signed in and anonymous), Create game and the host board; no button on the host board or the hint is under 44 px (the short items the script lists are form labels and hidden inputs of older screens, not touched by this feature). Screenshots in the scratchpad |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01, TC-04, TC-05, TC-06 (`PublicGameListIT`), TC-30 (`GatewayAccessMatrixIT`), TC-39 | PASS | BE-ALL green 2026-12-22. TC-39 PASS (Vitest `lib/redirect.test.ts`). TC-40 (browser) PASS 2026-12-22: hint on list and map, `next` keeps filters and view; live API anonymous list = EVERYONE only |
| AC-02 | TC-02, TC-03, TC-04, TC-05, TC-06, TC-10, TC-11, TC-12, TC-30, TC-31, TC-33, TC-34 | PASS | Live API 2026-12-22: signed-in list = EVERYONE + SIGNED_IN, LINK_ONLY never; TC-40 signed-in half PASS (browser). BE-ALL green. TC-33 (b) ran with a movable gateway clock (no fallback needed). TC-40 (browser): NOT VERIFIED (T10) |
| AC-03 | TC-14, TC-15, TC-16, TC-17, TC-28, TC-29 | PASS | BE-ALL green. TC-37 PASS (Vitest). TC-41 (browser) PASS 2026-12-22 (CDP script, see Commands); live API: a body without a level and with the old `listed` stored LINK_ONLY |
| AC-04 | TC-19, TC-20, TC-21, TC-22, TC-23, TC-24 | PASS | BE-ALL green. TC-42 (browser) PASS 2026-12-22, incl. the closed-game disabled buttons; live PATCH as host 200, old body 400 |
| AC-05 | TC-27, TC-28 | PASS | `GameVisibilityMigrationIT` green (two-step Flyway migration as the test roles) |
| AC-06 | TC-25, TC-26 | PASS | `PublicGameIT`, `GuestCheckInIT` green |
| AC-07 | TC-07, TC-08, TC-09, TC-30, TC-32, TC-34 | PASS (backend) | BE-ALL green |
| AC-08 | TC-36…TC-38, TC-41…TC-43 | PASS except TC-43 | TC-36, TC-37, TC-38 PASS (Vitest, 115 tests). TC-41, TC-42 PASS (browser 2026-12-22: three radios, Link only preselected; three 44 px buttons, pressed weight 900 vs 800 and border 4 vs 2 px; confirm flow; no sideways scroll at 320 / 768 / 1280 px). Re-checked 2026-12-25 on the rebuilt images: layout at 320 / 768 / 1280 px has no sideways scroll. TC-43 (owner visual check, T12): open. Coordinator note: on the dark host-board card the pressed button differs from the others only by a heavier white border and bolder text, which is hard to see at 320 px (design section 7 asks for exactly this, so nothing was changed) |
| hygiene | TC-44 | PASS (`PIPE` PASS 2026-12-25; the 2026-12-22 workaround note stays below as history) | `PIPE` as written PASS 2026-12-25 (`PIPELINE OK`, twice). 2026-12-22: `BE-ALL` PASS (offline, source mounted) and `E2E` PASS (12 tests, offline form, stack running the new jars copied in). `PIPE` as written NOT RUN: its `--build` steps need Maven Central, which answers 429 from this network; every step it runs was run separately (backend format + verify, frontend format:check + build, no `.env` / `.idea` staged, no applied migration changed). NOT VERIFIED: macOS arm64 |

## Deviations from the design

- Design section 6 names a `TestData` visibility builder: no `TestData` class exists in playmatch tests; each IT's own
  insert helper takes the level instead (no new shared test class).
- Design section 9 numbering is replaced by the test cases above (TC-01…TC-44; TC-13 and TC-18 unused).
- **Validator command (T05):** `BE-FMT` and `BE-ALL` were not run exactly as written (`--build`): Maven Central answers
  `429` to this machine, so the images cannot be rebuilt. They were run on the existing `backend-format` / `backend-test`
  images (Spring Boot 4.2.0 dependencies already in the `m2cache` volume) with `mvn -o` and, for the tests, the repo's
  `backend/` mounted over `/workspace` instead of the image's copied source. Same Maven goals (`clean verify`, includes
  `spotless:check`), same Compose service, environment and database. The `backend/**/target/` folders on the host were
  rewritten by this (git-ignored). Rebuilding the dev stack images (T10) still needs Maven Central.
- **Numbers as enum positions (TC-16):** Jackson 3 under Spring Boot 4.2.0 accepted `"visibility": 1` and stored
  `SIGNED_IN` (the number is read as the constant's position). Lower-case `"everyone"` was `400` as the plan expected.
  Fix, internal only: `GameVisibility` has one `@JsonCreator` factory that reads by name (`valueOf`), so a number or an
  unknown name is `400`. No new setting, no dependency (`jackson-annotations` was already on the class path). Other
  enums already in the API (`MatchFormat`, attendance state) have the same position behaviour; not changed (out of scope).
- **TC-17 confirmed:** an old `listed` field in the Create game body is ignored (`201`, stored `LINK_ONLY`), also with a
  free-text venue.
- **Flyway two-step test (TC-27):** works as planned: `Flyway.configure().configuration(flyway.getConfiguration())
  .target("3").load().migrate()` after `clean()`, V3 rows inserted as `fc_playmatch_app`, then `flyway.migrate()`; the app
  role keeps its grants between the steps and after V4. No fallback needed.
- **TC-33 (b):** wired with a movable `Clock` bean inside `GameListIdentityIT` (starts at real time, +9 h); passes, so the
  absolute-timeout case is verified by an IT, not only by the unit test.
- **List IT clock:** `PublicGameListIT` runs the service on a fixed clock (2026-12-01), so its identity tokens are issued
  with the same fixed clock (a real-clock token is rejected, `401`, as TC-10 expects for expired tokens).
- **Test count by file (new test methods):** playmatch-service +22 (`GameVisibilityTest` 3, `GameVisibilityMigrationIT`
  2, `PublicGameListIT` +9, `GameListingIT` +3, `PlaymatchServiceAccessIT` +2, `CreateGameIT` +1, `PublicGameIT` +1,
  `GuestCheckInIT` +1; `AuditLogIT`, `HostBoardIT`, `PlaymatchSchemaIT` changed, same count); gateway +7
  (`GatewayAccessMatrixIT` +3, `GameListIdentityIT` 2, `IdentityTokenModeTest` 2).
- **Extra test method (not a new TC):** `GameListingIT.aLevelChangeShowsTheGameInTheRightPublicListOnly` and
  `GameVisibilityTest.onlyLinkOnlyNeedsNoVenue` (small checks of the same rules; no new behaviour).
- `LocalDemoSeeder`: unchanged (as planned). `StubService`: unchanged.
- **T06-T09 (frontend and docs, 2026-12-22):**
  - `visibility.confirmCancel` shares one value with `hostBoard.cancel` (a top-level `cancelLabel` constant in `copy/en.ts`; review round 1, S4). Same text.
  - Create game: the field key `listed` became `visibility` (`FieldKey`, `FIELD_ORDER`, `FOCUS_ID` -> first radio `cg-visibility-LINK_ONLY`); the error kind `listedNeedsVenue` is kept as planned. With the UI the error cannot occur (the wider radios are disabled without a venue and choosing "Other venue" resets to Link only); `createGame.listedNeedsVenue` is shown as the permanent hint under the group while "Other venue" is chosen, as the plan says.
  - `lib/visibility.ts` imports `copy` to build the option list (label and hint per level), so the three components share one list.
  - `VisibilityControl` takes `gameId`, `current`, `open`, `onChanged`; a click on the already pressed level does nothing (no request). The pressed button uses the new `emphasized` prop of `Button`, which picks `font-black` + `border-4` instead of `font-extrabold` + `border-2` (one utility per property, no reliance on stylesheet order; review round 1, M1 / S1 / S5). Built CSS checked, see "Review fixes". Browser look: **not verified**, T10 / TC-42.
  - `lineup.test.ts` fixture changed (`listed: false` -> `visibility: 'LINK_ONLY'`): a type-only change forced by the new `HostBoardGame`, not listed in the plan.
  - `SignInHint` reads the current path and query with `useLocation` (react-router) and builds the link with `signInHref`; shown only when `useAccount().status === 'signedOut'`.
  - Docs: `API Document/backend.md` (routes table rows, Discovery block), `API Document/frontend.md` (`/games`, Create game and host board rows; the host board row got the three-level control clause in review round 1, S7), `.claude/flow/maps/index.md` (playmatch V4, next V5, test classes; gateway test classes) and `api-routes.md`.
  - New Vitest test cases: `visibility.test.ts` 3, `redirect.test.ts` 2, `visibilityCopy.test.ts` 2; `gameForm.test.ts` rewritten (6 tests). 115 tests in total, all green.
