# F30 design — Game visibility

Status: `APPROVED` (drafted 2026-12-22; Gate 1 approved by the owner 2026-12-22, D-1…D-7 and OD-47…OD-49 as recommended, copy table approved)

Naming: the play event is a **game** (OD-22); "session" below means only the login (HTTP) session. "Find a game" is the
page `/games` (list and map, Game list with filters F22 and Game map F23).

Branch: `feature/game-visibility` (checked out; based on `main` `14139e2`).

## 1. Summary

Today a host either keeps a game off Find a game (default) or turns "Show in Discovery" on (F22). A listed game is
shown to **anyone**, signed in or not. The list route never knows who is asking: the gateway forwards public routes
without an identity token (read in `IdentityTokenFilter` and `GatewayRoutes`: only `HOST` routes get one).

After this feature:

- **Three levels per game** (OD-33 a): "Link only", "Signed-in players", "Everyone". Stored as one column
  `game.visibility` with the values `LINK_ONLY`, `SIGNED_IN`, `EVERYONE` (D-2). It replaces the boolean `listed`.
- **Default for a new game: "Link only"** (recommended, product question OD-47; the decided OD-35 text says otherwise,
  see section 10). "Everyone" is never a default (OD-33).
- **The list knows the caller.** On `GET /api/v1/public/games` (and only there) the gateway adds the identity token
  **when** a signed-in account calls; an anonymous call goes through as today, without a token (D-3). playmatch-service
  then filters in SQL: anonymous → `EVERYONE` games only; signed-in account → `EVERYONE` + `SIGNED_IN`. `LINK_ONLY`
  games are never listed. Same route, same response fields; only the rows differ (D-4).
- **A visitor with only a guest cookie counts as not signed in** (recommended, OD-48): a guest is a walk-in with a
  credential for one game, not an account.
- **Host controls.** Create game: the "Show in Discovery" checkbox becomes a three-option radio group. Host board: the
  "Shown in Discovery: On / Off" switch becomes three buttons, one per level; moving a game to "Everyone" on the board
  asks for a confirmation first (D-5). The existing host route `PATCH /api/v1/host/games/{gameId}/listing` stays; its
  body changes from `{"listed": …}` to `{"visibility": …}` (D-4).
- **Sign-in hint.** A visitor who is not signed in sees one line above the results, in list and map view: "Sign in to
  see more games." linking to `/login?next=<this page with its filters>` (OD-34 a; D-7).
- **Migration** (OD-35 a): games listed today become `SIGNED_IN`; unlisted games become `LINK_ONLY`. New playmatch
  migration `V4__game_visibility.sql`; V1–V3 untouched. It drops the old `listed` column and its index after copying,
  which needs the owner's explicit consent (hard rule 3; D-2).
- **No listing abuse control now** (recommended, OD-49): signup is off on every server until Legal readiness, listing
  already needs a venue from the fixed list, and the production launch gate gets a line to revisit it.

What it reuses: `ListedGameQuery` (one more WHERE fragment), `GameListingService` (same lock and checks),
`CallerIdentity` + `CallerIdentityArgumentResolver` (unchanged), `IdentityToken` v2 (`aud` + method + path), the gateway
route table, rate-limit group `public-reads` (route stays `PUBLIC`), `useAccount`, `ConfirmDialog`, `Button`,
`safeNextPath`, `JsonAllowlist`, `TestData`.

What it does not add: no new route, no new internal route, no new service, no dependency, no config value, no new
screen. One changed route body (listing), one changed request field (Create game), one changed host-board field.

### Now → after → trade-off

| Area | Now | After | Faster / slower / risk, and why |
|---|---|---|---|
| Who sees a listed game | Anyone, signed in or not | "Everyone" games: anyone; "Signed-in players" games: signed-in accounts only | Fewer games for anonymous visitors (all of today's listed games move to "Signed-in players"). Less of the schedule open to crawlers. Not a strong barrier once signup is on: anyone can make an account; the game link stays open (AC-06) |
| List request | No identity on the way to playmatch | Signed-in callers' list requests carry a 30 s identity token bound to playmatch + `GET` + the path | Same speed (one HMAC per request, already done for host routes). Risk: a second route kind carries tokens; covered by gateway and service tests |
| Data | `listed BOOLEAN` + `CHECK (NOT listed OR venue_id IS NOT NULL)` | `visibility` text with a `CHECK` on the three values + `CHECK (visibility = 'LINK_ONLY' OR venue_id IS NOT NULL)` | One column, no impossible combinations. Dropping `listed` is irreversible (data copied first; needs consent) |
| Host UI | One switch (2 states) | Three options; a confirm before "Everyone" on the board | One more tap for the widest level, on purpose |
| Anonymous page | List only | List + one sign-in line | One extra `GET /api/v1/me` per page load (already made by other pages through `useAccount`) |

## 2. Blueprint and other references

- §1: "No public discovery, payments, physical court inventory or singles optimization in the first release." → post-MVP
  work (owner roadmap order 2026-12-10, step 5, L-30).
- §3 (Visibility and permission contract): anyone may "View public session page (time, venue, number of courts, basic
  status)"; "The public page should not reveal the complete roster."; "Apply ownership checks in the Spring API as well
  as hiding controls in the UI."
- §7: "Store only necessary personal data" → no new personal data; the level is a property of the game.
- §11: "Any signed-in account may create a session; the creator is its sole host. Host authority is checked by
  `play_session.host_user_id`, not a global `ADMIN` flag." → only the host changes the level (`AccessPolicy.requireHost`).
- §13: "Never accept `hostUserId`, `playerId`, or `attendanceId` from a client as proof of its identity; derive them from
  the signed-in principal or scoped guest credential." → the list learns "signed in" only from the identity token.
- §13: "Use `400` invalid payload, `401` missing/expired identity, `403` authenticated but no permission, `404` unknown or
  private resource not visible, `409` state conflict."
- §15: "The host access policy takes `(principalUserId, sessionId)` and checks the persisted owner for **every** host
  mutation".
- §16: "The player's page does **not** load the host board then hide fields in CSS." → applied here: the browser never
  receives games it may not see; filtering is in SQL, not in React.
- Owner decisions (ROADMAP §5): OD-33 (three levels, Public off by default), OD-34 (a) (anonymous sees only Public games
  plus a sign-in line; exact copy approved in this design), OD-35 (a) (listed games become "Signed-in players"), OD-41
  (a) (any account may host; this feature revisits listing abuse).
- Prior designs changed here: Game list with filters (F22) §3.1, §3.3, §3.4, §4, §5 and D-3 (OD-29: the host can change
  the listing while the game is open — kept); Game map (F23) §3 (same list answer — kept); Attendance management design
  3.2 (identity token v2: `aud` + method + path — reused).
- Code read for this design: gateway `GatewayRouteTable`, `GatewayRoute`, `GatewayRoutes`, `IdentityTokenFilter`,
  `HeaderSanitizer`, `RouteAccess`, `GatewaySecurityConfig` (route rules, `Cache-Control: no-store` on `/api/`, filter
  order), `RateLimitFilter` (group choice), `GatewayAccessMatrixIT` (list and listing rows); common-web
  `CallerIdentity`, `CallerIdentityArgumentResolver`, `AuditLog.around`; playmatch `V3__venue_and_listing.sql`,
  `ListedGameQuery`, `PublicGameListController`, `GameListingService`, `HostGameListingController`, `SetListingRequest`,
  `HostListingResponse`, `CreateGameRequest`, `GameService`, `HostBoardResponse` / `HostBoardQuery` (fields),
  `VenueQuery`, `MatchFormat`, `PlaymatchServiceAccessIT` and `PublicGameListIT` (method names); frontend
  `FindGamePage`, `GameStrip`, `useAccount`, `api/account.ts`, `lib/redirect.ts`, `ConfirmDialog`, `copy/en.ts`
  (host board, discovery, create game blocks), Create game listing usages (grep); `deploy/web/Caddyfile` (cache lines);
  `API Document/backend.md` (Discovery block).

## 3. API contract

Caller kinds below: **anonymous** (no session, no guest cookie), **guest** (only a guest cookie of some game), **member**
(signed-in account that is neither this game's host nor relevant), **host** (signed-in account that hosts the game),
**other account** (signed-in, not the host). All answers keep `Cache-Control: no-store` (gateway, every `/api/` answer).

### 3.1 `GET /api/v1/public/games` — the list (CHANGED behaviour, same route and fields)

| Item | Value |
|---|---|
| Caller | anyone |
| Identity source | none for anonymous and guest; for a signed-in account the gateway adds `X-Internal-Identity` (token v2: `aud=playmatch-service`, `GET`, path `/api/v1/public/games`; the query string is not part of the bound path, as today). playmatch builds `CallerIdentity` from it only |
| Access check | none (public route); the query chooses the levels from the caller kind |
| Request | unchanged: `date`, `from`, `area` (repeatable), `format`, `maxPriceVnd` (F22 §3.1) |
| Rows per caller | anonymous, guest (OD-48 a): `visibility = 'EVERYONE'`. member, host, other account: `visibility IN ('EVERYONE','SIGNED_IN')`. Never `LINK_ONLY`. All other F22 rules unchanged (`state = 'OPEN'`, active venue, time window, filters, 100 cap + `more`) |
| Response | `200 {"games": [ListedGame…], "more": boolean}`, same for every caller |
| `ListedGame` | unchanged: `publicCode`, `title`, `venue {name, area, address, latitude, longitude}`, `startsAt`, `endsAt`, `courtCount`, `matchFormat`, `minSets`, `pricePerPerson` |
| Allowed response keys | exactly the F22 allowlist, for **both** anonymous and account answers. No `visibility`, no `gameId`, no host, no counts (D-4: no field tells the visitor which level a game has) |
| Errors | unchanged: `400 VALIDATION_FAILED`; `503 SERVICE_UNAVAILABLE`. New: `401 UNAUTHENTICATED` only if a token is present but invalid (resolver rule, unchanged code; only the gateway can send one) |

Example (anonymous; one `EVERYONE` game; the `SIGNED_IN` game at the same venue is absent):

```json
{"games":[{"publicCode":"FRI7Q2K9","title":"Friday doubles","venue":{"name":"Demo venue 1","area":"District 1",
"address":"Demo address, not a real venue","latitude":10.776,"longitude":106.700},"startsAt":"2026-12-24T11:00:00Z",
"endsAt":"2026-12-24T14:00:00Z","courtCount":2,"matchFormat":"DOUBLES","minSets":6,"pricePerPerson":null}],"more":false}
```

The signed-in answer has the same shape with the `SIGNED_IN` game added in time order.

### 3.2 `PATCH /api/v1/host/games/{gameId}/listing` — set the level (CHANGED body; route unchanged)

| Item | Value |
|---|---|
| Caller | this game's host |
| Identity source | identity token v2 (`aud` + `PATCH` + path), `AccessPolicy.requireHost` in `GameListingService` (unchanged) |
| Request | `{"visibility": "LINK_ONLY" \| "SIGNED_IN" \| "EVERYONE"}`, JSON only, CSRF header required (unchanged gateway rules; body-size cap already covers this path) |
| Response | `200 {"visibility": "<stored value>"}` (host audience; `HostListingResponse` changes its field) |
| Per caller | anonymous `401`; guest `401`; other account `403 FORBIDDEN`; host `200`; no CSRF `403 CSRF_TOKEN_INVALID` (gateway) |
| Errors | `400 VALIDATION_FAILED`: body missing, not JSON, `visibility` missing or not one of the three, or `SIGNED_IN`/`EVERYONE` on a game without an active venue from the list (`LINK_ONLY` always allowed while open). `404 NOT_FOUND` unknown or malformed id. `409 STATE_CONFLICT` game not `OPEN` (any value; row unchanged) |
| Same value again | `200`, row unchanged (idempotent, as today) |
| Audit | one line `GAME_LISTING_SET` with ids only, as today (no new action; the level is not logged — D-4) |

### 3.3 `POST /api/v1/games` — Create game (CHANGED request field)

- `listed` (boolean) is replaced by `visibility` (optional string, one of the three; missing → `LINK_ONLY`, OD-47).
- `SIGNED_IN` or `EVERYONE` without `venueId` → `400 VALIDATION_FAILED` (same rule as `listed` today). An unknown value
  → `400`.
- A body that still sends `listed` is not supported after this change (frontend and backend ship together). Whether
  Jackson ignores or refuses an unknown field under the pinned Spring Boot 4.2.0 / Jackson version is **not verified**;
  the Gate 2 test cases fix the expected answer after a check.
- Response unchanged (`{gameId, publicCode}`). Callers: anonymous / guest `401`, any account `201`/`200` as today.

### 3.4 `GET /api/v1/host/games/{gameId}/board` — host board (CHANGED field)

`game.listed` (boolean) is replaced by `game.visibility` (string). `game.venueFromList` stays. Host audience only; no
other caller gets this record (unchanged route rules: anonymous / guest `401`, other account `403`).

### 3.5 Routes that do not change (stated for the privacy check, AC-06 / AC-07)

| Route | Every level | Note |
|---|---|---|
| `GET /api/v1/public/games/{publicCode}` | answers for `LINK_ONLY`, `SIGNED_IN`, `EVERYONE` alike; no `visibility` field | the link is the way in for every level (OD-33, L-30) |
| `POST /api/v1/public/games/{publicCode}/guests` | check-in works at every level | gateway-local route, unchanged |
| `GET /api/v1/public/venues` | returns venues only, no game data | cannot leak a game; unchanged |
| `GET /api/v1/host/games` | unchanged ("Games you host") | host's own games at any level |

### 3.6 Gateway change (no new route)

- Route table: the `public-games-list` line gets the audience `playmatch-service`. Its access stays `PUBLIC` (so the
  security rule stays `permitAll` and the rate-limit group stays `public-reads`, 120/min per address).
- `GatewayRoute`: a `PUBLIC` route with an audience means "forward the token when there is a signed-in account".
- `IdentityTokenFilter`: three modes instead of on/off — `REQUIRED` (HOST routes, as today: no account → 401),
  `OPTIONAL` (the list: account → token; none → forward without a token), `NONE` (all other routes, as today). The
  header sanitizer still runs first, so a client-sent `X-Internal-Identity` is always dropped.
- Anonymous list answers still set no cookie (existing `GatewayAccessMatrixIT` assertion kept): reading the security
  context does not create an HTTP session.
- An expired or ended login is anonymous here: the absolute-timeout and session-revalidation filters run for every
  request (read in `GatewaySecurityConfig`; not yet tested for this route — TC-06).

**Needs owner approval:** the identity token now also travels on one public route (signed-in callers of the list). No
new route, no new internal route.

## 4. Data and transactions

New migration `backend/services/playmatch-service/src/main/resources/db/migration/V4__game_visibility.sql` (V1–V3
untouched; the playmatch folder holds V1–V3 today, read 2026-12-22):

```sql
ALTER TABLE game
  ADD COLUMN visibility VARCHAR(16) NOT NULL DEFAULT 'LINK_ONLY'
    CONSTRAINT ck_game_visibility CHECK (visibility IN ('LINK_ONLY', 'SIGNED_IN', 'EVERYONE'));
-- OD-35 (a): every game listed today becomes "Signed-in players"; unlisted games stay "Link only".
UPDATE game SET visibility = 'SIGNED_IN' WHERE listed;
ALTER TABLE game
  DROP CONSTRAINT ck_game_listed_needs_venue,
  ADD CONSTRAINT ck_game_visible_needs_venue CHECK (visibility = 'LINK_ONLY' OR venue_id IS NOT NULL);
DROP INDEX ix_game_listed;
CREATE INDEX ix_game_visible ON game (state, starts_at) WHERE visibility <> 'LINK_ONLY';
ALTER TABLE game DROP COLUMN listed;   -- only with the owner's consent (D-2); otherwise this line is left out
```

- Values UPPER_SNAKE, identical to a new Java enum `GameVisibility` (conventions: enum constants equal the DB `CHECK`
  values). Exact SQL is a sketch; the Gate 2 plan fixes it.
- Existing rows: `listed = true` already implies `venue_id IS NOT NULL` (old check), so the new check holds for every
  migrated row.
- Rows on the staging server: the migration runs at the next deploy of playmatch-service; the database dump taken before
  every deploy (Staging deployment design) is the way back. Staging is not deployed yet (F28 `IN_PROGRESS`).
- Rows on the owner's machines: same migration at the next `docker compose up -d --build playmatch-service`.

Transactions:

- **Create game:** unchanged, one transaction (venue read + insert); `visibility` written instead of `listed`.
- **Set level:** `GameListingService.setVisibility`, one `@Transactional` method: `requireHost`, game row
  `SELECT … FOR UPDATE OF g` (as today), state check (`OPEN` else 409), venue check for `SIGNED_IN` / `EVERYONE`, one
  `UPDATE`. A 409 or 400 writes nothing (row and row counts unchanged — tested).
- **List:** read-only query, no transaction annotation (as today).

Invariants: `visibility` never null; non-`LINK_ONLY` only with a venue from the list; the level of a `CLOSED` game
cannot change (it is not listed anyway).

## 5. Domain rules

- **Levels:** `LINK_ONLY` (not in Find a game), `SIGNED_IN` (Find a game for signed-in accounts), `EVERYONE` (Find a game
  for everyone). The link and guest check-in work at every level.
- **Who sees what** (OD-34 a, OD-48): anonymous and guest-only → `EVERYONE`; any signed-in account → `EVERYONE` +
  `SIGNED_IN`. The host sees their own `LINK_ONLY` games only under "Games you host", not in Find a game (AC-02).
- **Default:** `LINK_ONLY` for every new game (OD-47 recommendation). Create game preselects "Link only".
- **Changing the level:** the host, while the game is `OPEN`, in any direction (OD-29 kept). `SIGNED_IN` / `EVERYONE`
  need an active venue from the list (F22 rule kept). No undo needed: picking another level is the undo.
- **Confirmation:** on the host board, choosing "Everyone" opens a confirm dialog; the other two levels save at once
  (D-5). On Create game the choice is part of the form; no dialog.
- **What "Signed-in players" protects:** casual and automated anonymous browsing of the schedule. It is not access control
  on the game: anyone with the link opens it, and once signup is on anyone can get an account. The option hint says
  this plainly.
- **Abuse:** no cap or review of listed games now (OD-49 recommendation); revisit before signup is turned on in
  production (L-36).

## 6. Backend components

| File | New/changed | Pattern | Notes |
|---|---|---|---|
| `playmatch/.../db/migration/V4__game_visibility.sql` | new | Flyway | section 4 |
| `playmatch/.../game/GameVisibility.java` | new | state-like enum (values = DB `CHECK`) | three constants; no transitions (any → any while open) |
| `playmatch/.../game/CreateGameRequest.java`, `GameService.java` | changed | request record + command service | `listed` → `visibility` (default `LINK_ONLY`); venue rule |
| `playmatch/.../game/SetListingRequest.java`, `HostListingResponse.java` | changed | records | field `visibility` (`@NotNull GameVisibility`) |
| `playmatch/.../game/GameListingService.java` | changed | command service | `setVisibility`; same lock and checks |
| `playmatch/.../game/HostGameListingController.java` | changed | thin controller | passes the enum; audit unchanged |
| `playmatch/.../discovery/PublicGameListController.java` | changed | thin controller | takes `CallerIdentity`, passes the allowed levels to the query |
| `playmatch/.../discovery/ListedGameQuery.java` | changed | `*Query` | `g.visibility IN (:levels)` replaces `g.listed`; levels chosen from the caller kind in one small pure method (unit-tested) |
| `playmatch/.../board/HostBoardQuery.java`, `HostBoardResponse.java` | changed | `*Query` + host record | `listed` → `visibility` |
| `playmatch/.../seed/LocalDemoSeeder.java` | check only | — | seeds no listed games today (comment read); change only if it writes `listed` (not verified beyond the comment) |
| `gateway/.../routing/GatewayRoute.java`, `GatewayRouteTable.java`, `GatewayRoutes.java`, `IdentityTokenFilter.java` | changed | route table + filter | section 3.6; `RouteAccess` unchanged |
| Tests | changed/new | `PublicGameListIT`, `GameListingIT`, `CreateGameIT`, `HostBoardIT`, `PlaymatchServiceAccessIT`, `GatewayAccessMatrixIT`, `AuditLogIT` (if it sends `listed`), `TestData` (visibility builder), unit test for the level choice and the filter mode; migration test (section 9) | section 9 |

## 7. Frontend

- **Data:** `api/types.ts`: `type GameVisibility = 'LINK_ONLY' | 'SIGNED_IN' | 'EVERYONE'`; `HostBoardGame.visibility`
  replaces `listed`; Create game request `visibility?` replaces `listed?`; `HostListing` → `{ visibility }`.
  `api/host.ts`: `setListing` → `setVisibility({ gameId, visibility })` (same route). `api/discovery.ts` unchanged.
- **Shared option data:** `lib/visibility.ts` (pure): the three options in order, their label and hint keys, and
  `allowedLevels(venueFromList)` (only "Link only" without a venue from the list). Vitest.
- **Create game** (`CreateGamePage.tsx`, `gameForm.ts`): a `<fieldset>` with `<legend>` "Who can find this game" and
  three native radio inputs (label + hint each, ≥ 44 px rows, visible focus). "Link only" preselected. Without a venue
  from the list the other two are disabled and the existing "pick a venue" hint (changed text) explains why; switching
  the venue back to "Other venue" resets the choice to "Link only" (as the checkbox resets today).
- **Host board** (`GameStrip.tsx` → a new `VisibilityControl.tsx` in `features/host-board/`): label "Who can find this
  game", three `<button aria-pressed>` (same pattern as today's switch and `ViewSwitch`), text on every button, the
  pressed one also marked by a heavier border and the word in bold (not colour alone). Shown when the game has a venue
  from the list (as today); disabled while saving or when the game is not open. Tapping "Everyone" opens
  `ConfirmDialog`; "Link only" and "Signed-in players" save at once. States via `useMutation`: saving (buttons
  disabled), success / conflict (board reloads, as today), error (existing error line).
- **Find a game** (`FindGamePage.tsx` + new `features/discovery/SignInHint.tsx`): `useAccount()`; when `signedOut`, one
  line above the view switch (list and map): "Sign in to see more games." The words "Sign in" are a link to
  `/login?next=` + the current path and query (filters and `view=map` survive; `safeNextPath` already keeps path +
  query + hash). While the account check is loading or failed: no line (the list still loads). Signed in: no line.
  The page does not hide or filter games itself; it shows what the server sent.
- **Map:** no separate change; it uses the same answer. The hint sits above the switch, so it shows in both views.
- **States:** list/map states unchanged (loading / empty / success / error). Empty answer for an anonymous visitor: the
  existing empty message, with the sign-in line still above it.
- **Layout:** 320–767 px: the control's three buttons wrap onto lines of their own when needed (full width, ≥ 44 px);
  hint line wraps. 768 px+: buttons in one row. The radio group on Create game is one column at every width.
- **Removed copy keys:** `hostBoard.listed`, `listedOn`, `listedOff`, `createGame.listed`, `createGame.listedHint` stop
  being used and are removed from `copy/en.ts` with the code that used them (part of this change, not a file deletion).

### Copy

All strings below are NEW or CHANGED and **need owner approval**. The three level names are the owner's words from OD-33.

| Key | Text | Source | Approved |
|---|---|---|---|
| `visibility.label` | Who can find this game | NEW | approved 2026-12-22 |
| `visibility.linkOnly` | Link only | OD-33 (owner's label) | approved 2026-12-22 (casing as shown) |
| `visibility.signedIn` | Signed-in players | OD-33 (owner's label) | approved 2026-12-22 (casing as shown) |
| `visibility.everyone` | Everyone | OD-33 (owner's label) | approved 2026-12-22 |
| `visibility.linkOnlyHint` | Not shown in Find a game. Only people you send the link to can open it. | NEW | approved 2026-12-22 |
| `visibility.signedInHint` | Shown in Find a game to people signed in to FairCourt. Anyone with the link can still open it. | NEW | approved 2026-12-22 |
| `visibility.everyoneHint` | Shown in Find a game to everyone, without signing in. | NEW | approved 2026-12-22 |
| `visibility.joinNote` | You still approve every player who asks to join. | NEW (replaces `createGame.listedHint`) | approved 2026-12-22 |
| `createGame.listedNeedsVenue` | Pick a venue from the list to show this game in Find a game. | CHANGED (was "… in Discovery.") | approved 2026-12-22 |
| `visibility.confirmTitle` | Show this game to everyone? | NEW | approved 2026-12-22 |
| `visibility.confirmBody` | Anyone can find it in Find a game without signing in. They see the title, venue, time, courts, format and price. | NEW | approved 2026-12-22 |
| `visibility.confirmAction` | Show to everyone | NEW | approved 2026-12-22 |
| `visibility.confirmCancel` | Cancel | existing word (`hostBoard.cancel`) reused | approved 2026-12-22 (reuse) |
| `discovery.signInHint` | Sign in to see more games. ("Sign in" is the link) | OD-34 (a) line, exact copy approved here | approved 2026-12-22 |

Unchanged: the discovery intro "Open walk-in games in Ho Chi Minh City. …" (still true for both audiences), empty
message, error copy, the public game page.

## 8. Security and privacy checklist

- [x] Identity only from the identity token (signed by the gateway from its session); never from query, body or path.
      A client-sent `X-Internal-Identity` is dropped by the header sanitizer before the token is added (unchanged).
- [x] The token on the list route is bound to `playmatch-service` + `GET` + `/api/v1/public/games` and lives 30 s; it
      cannot be replayed on a host route (different method/path) — tested (TC-05).
- [x] `SIGNED_IN` and `LINK_ONLY` games never reach an anonymous or guest-only answer: filter in SQL with named
      parameters; the venue route holds no game data; the map uses the list answer (TC-01…TC-03, TC-08).
- [x] No new field in any public answer; `visibility` appears only in host records (board, listing answer).
- [x] Host route: `AccessPolicy.requireHost` (unchanged), CSRF on, JSON only, body cap (unchanged), audit line
      (unchanged).
- [x] Same URL answers differently per caller: safe for caches because every `/api/` answer is `no-store` (gateway) and
      Caddy forwards the API without its own cache header (`deploy/web/Caddyfile`, read 2026-12-22). No `Vary` needed;
      if `no-store` is ever relaxed for this route, `Vary: Cookie` becomes required (noted in the code comment).
- [x] No personal data added or logged; request logs keep method, path, status, time (no query, no headers).
- [ ] Rate limit: unchanged (`public-reads` 120/min per address). Account-based scraping of `SIGNED_IN` games is
      limited only by that; accepted for now (OD-49).
- Privacy note (not legal advice): game titles are host-written free text. At "Everyone" they become readable without an
  account (as all listed games are today). The confirm dialog lists what is shown. Whether hosts need guidance about
  personal data in titles belongs to Legal readiness (L-35); not verified against Law 91/2025.
- OWASP / NIST: no new authentication or session mechanism; the existing account session and token rules (Account
  login design, Attendance management design 3.2) apply unchanged. No standard was re-read for this design.

## 9. Test plan (draft; full Given / When / Then with oracles at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | anonymous list: one game per level, all open + active venue → only `EVERYONE` returned | playmatch IT (`PublicGameListIT`) |
| TC-02 | AC-02 | account token: `EVERYONE` + `SIGNED_IN`, never `LINK_ONLY`; host's own `LINK_ONLY` game absent | playmatch IT |
| TC-03 | AC-01, AC-02 | every F22 filter, the 100 cap and `more` still apply per audience (cap counted after the level filter) | playmatch IT |
| TC-04 | AC-07 | `JsonAllowlist` on the list answer for anonymous **and** account callers; venue answer unchanged | playmatch IT |
| TC-05 | AC-02, AC-07 | gateway: anonymous list forwarded without token and without `Set-Cookie`; signed-in list forwarded with one token valid only for `playmatch-service` + `GET` + list path; client-sent `X-Internal-Identity` dropped; guest-cookie-only forwarded without token | `GatewayAccessMatrixIT` |
| TC-06 | AC-02 | gateway: absolute-timeout-expired login → list forwarded without token | gateway IT |
| TC-07 | AC-02 | service: invalid token on the list → 401; token for another path → 401; no token → anonymous rows | `PlaymatchServiceAccessIT` |
| TC-08 | AC-07 | map/venue: `GET /public/venues` unchanged; frontend map draws only answer rows (no extra request) | IT + browser |
| TC-09 | AC-03 | Create game: no `visibility` → `LINK_ONLY`; `SIGNED_IN`/`EVERYONE` without venue → 400, no row; unknown value → 400 | playmatch IT (`CreateGameIT`) |
| TC-10 | AC-04 | listing route: host each level → 200 + stored; other account 403; anonymous / guest 401 (gateway + service); no CSRF 403 | `GameListingIT`, `PlaymatchServiceAccessIT`, `GatewayAccessMatrixIT` |
| TC-11 | AC-04 | closed game → 409 for every value, row and `game` row count unchanged; inactive venue + `EVERYONE` → 400, row unchanged | playmatch IT |
| TC-12 | AC-05 | migration: rows at V3 (listed with venue, unlisted with venue, unlisted without venue) → after V4: `SIGNED_IN`, `LINK_ONLY`, `LINK_ONLY`; constraints present; `listed` gone (if D-2 consent) | migration IT (method at Gate 2; see "Not verified") |
| TC-13 | AC-06 | public game page and guest check-in answer for a game at each level | playmatch IT + gateway IT |
| TC-14 | AC-04 | host board answer has `visibility`, no `listed` | `HostBoardIT` |
| TC-15 | AC-08 | `lib/visibility.ts` (order, allowed levels without venue); `gameForm` default and venue reset | Vitest |
| TC-16 | AC-01, AC-08 | browser: anonymous sees hint in list and map, link keeps filters and `view`; signed in: no hint; board control by keyboard, confirm dialog for "Everyone", 320 / 768 / 1280 px | headless browser |
| TC-17 | all | schema boundary test, pre-commit pipeline, E2E smoke (`HostGuestFlowE2E` does not touch Find a game — grep 2026-12-22 — expected unchanged) | pipeline |

## 10. Open decisions and assumptions

### Design decisions (this feature only) — waiting for the owner

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Default level of a new game (product question, see OD-47) | (a) Link only · (b) Signed-in players | **(a)**, see OD-47 |
| D-2 | Data model and migration | (a) one column `visibility` (3 values, `CHECK`), copy from `listed` per OD-35, then drop `listed` and its index · (b) same as (a) but keep `listed` in the table, unused · (c) keep `listed` and add a second boolean `public_listing` with `CHECK (NOT public_listing OR listed)` | **(a)**: one truth, no impossible combinations, matches the three-level choice. Dropping `listed` deletes a column after its data is copied: **needs explicit owner consent** (hard rule 3). (b) leaves a stale column that new code never updates — a trap for later queries. (c) has no drop but two flags to keep in step and translate in every layer |
| D-3 | How the list learns the caller | (a) gateway forwards the identity token on this one `PUBLIC` route when a signed-in account calls (optional mode) · (b) a second route for signed-in callers (`GET /api/v1/games`, `ACCOUNT`), the page picks one · (c) the page sends a hint and the server trusts it | **(a)**: no new route; the server decides from the session, never from the browser. (b) needs a new route and the page must know the sign-in state before fetching; a stale state gives a 401 or the smaller list. (c) is refused: identity from the client (§13) |
| D-4 | Response shape per audience | (a) one record `ListedGame` for both callers (identical public fields; the audience changes rows, not columns), allowlist tested for both; no `visibility` field · (b) two identical records `PublicListedGame` / `AccountListedGame` · (c) add `visibility` to the account answer so cards can say "Signed-in players" | **(a)**: the fields are the same public facts F22 approved; a second identical record adds code without protection. Deliberate reading of "never reuse a response record for a different audience" (conventions), stated here for approval. (c) adds a field and copy for no asked need |
| D-5 | Host controls | (a) Create game: radio group; board: three `aria-pressed` buttons, confirm dialog only when choosing "Everyone" on the board · (b) same, no confirm dialog · (c) radio group on the board too, saved on change | **(a)**: "Everyone" opens the game to the whole internet, so one deliberate extra tap; on Create game the submit button is already the deliberate step. (c) is unsafe with the keyboard: arrow keys move a radio selection and would save each level in turn |
| D-6 | Route for setting the level | (a) keep `PATCH /host/games/{gameId}/listing`, body `{"visibility": …}` · (b) a new route `/visibility` and remove `/listing` | **(a)**: no route added or removed; gateway table, rate-limit, body cap and audit stay as they are. Cost: the path name says "listing" while the body says "visibility" (both mean "where the game is listed") |
| D-7 | Sign-in hint | (a) one line "Sign in to see more games." above the results in list and map, link `/login?next=<current path + query>`, shown only when signed out (from `GET /me`) · (b) same line, link `/login?next=/games` (filters lost) · (c) the list answer carries a `signedIn` flag that drives the line | **(a)**: keeps the visitor's filters and view; no new response field (AC-07). Small race: if the login ends between the two requests the line can be missing once; it never shows games the caller may not see |

### Product questions → ROADMAP §5 (proposed, waiting for the owner)

| ID | Question | Options | Recommendation |
|---|---|---|---|
| OD-47 | What level does a new game start at? OD-35's decided text calls "Signed-in players" "the new default", but OD-33 only says "Public off by default", and the Game list design (owner 2026-12-01) made listing opt-in: off unless the host turns it on | (a) "Link only": a game shows in Find a game only when the host picks a level (today's behaviour) · (b) "Signed-in players": every new game with a venue from the list shows to signed-in accounts unless the host picks "Link only" | **(a)**: no host's game appears anywhere without their choice; it matches the 2026-12-01 decision; and (b) cannot apply to games with a typed venue anyway (listing needs a venue from the list), so (b) would be two defaults. If (a), the OD-35 row should read "(same level as the old listing)" — the owner's call, not changed here |
| OD-48 | What does a visitor who only holds a guest cookie (checked in to some game, no account) see in Find a game? | (a) the same as anyone not signed in: "Everyone" games and the sign-in line · (b) the same as a signed-in account | **(a)**: a guest cookie is a credential for one game, not an account, and the gateway does not read it on this route; (b) would need a guest kind in the identity token and a guest-cookie check on every list request for little use |
| OD-49 | Is any control against abuse of listing needed now (OD-41 left it to this feature)? | (a) none now; add "revisit listing abuse (cap, report button or review of "Everyone" games)" to the production launch gate (L-36), before signup is turned on there · (b) a cap on open listed games per account now (number chosen by the owner; new rule and copy) · (c) "Everyone" games need the owner's approval (new admin step) | **(a)**: signup is off on every server until Legal readiness (OD-44), so only seeded accounts can list; listing already needs a venue from the fixed list, a game lasts at most 12 hours and the list shows 7 days ahead. (b)/(c) add rules and screens before anyone can abuse them |

Assumptions (stop and ask if wrong): the identity-token rules (30 s, `aud` + method + path) need no change for a `GET`
route; one playmatch migration is enough (no auth or player change); no game data lives outside playmatch.

## 11. Out of scope

- Sign in with Google → L-34. Phone OTP → L-38.
- Host name, group name, slots left on the cards → L-23. Home "games near you" → L-21.
- A badge on cards telling a signed-in player which level a game has → not requested (D-4 c).
- A cap, report button or review for listed games → OD-49 (later, launch gate).
- Hosts adding venues; real venue list (OD-27 still waits for the owner's list).
- Final privacy wording about game titles → L-35.
