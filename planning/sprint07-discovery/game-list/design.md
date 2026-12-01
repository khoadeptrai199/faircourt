# F22 design — Game list with filters

Status: `APPROVED` (2026-12-01, by owner: all recommendations — D-1 (a)+(b), D-2 (a), D-3 (a), D-4…D-8 as written, copy table as written)

Branch: `feature/game-list`, from `main` (`3d57f03`).

## 1. Summary

Today a game is reachable only by its shared link (`/g/:publicCode`). Nobody can find a game they were not sent.

After this feature:

- **Venue list.** playmatch-service keeps a small list of Ho Chi Minh City badminton venues: name, address, area, latitude and longitude. When creating a game the host picks a venue from the list, or types another venue as today.
- **Show in Discovery.** Create game gets a checkbox "Show in Discovery", off by default (owner 2026-12-01). It needs a venue from the list. On the host board the host can turn it off or on again while the game is open.
- **Find a game.** A new public page `/games` lists the listed games that are open and not over, soonest first. Filters: day and start time, area, singles / doubles, highest price per person, distance from me.
- **Distance is computed in the browser.** The list answer carries each venue's coordinates (public facts about a venue). After "Use my location" the browser sorts and filters by distance itself; the visitor's location is never sent to the server and never stored (backlog L-21 privacy note).
- Each card links to the existing public game page, so join / check-in works as today.

Reused: `PublicGameQuery` style read model (`JdbcClient`, allowlisted columns), gateway route table + access matrix, `useAsync`, `StatusBadge`-free cards, Create game form, host board `GameStrip`. New reusable piece: a pure `lib/distance.ts` (haversine), used again by the map (F23).

Not a blueprint MVP feature: blueprint §1 says "No public discovery … in the first release". Owner direction 2026-11-17 (L-18) and request 2026-12-01 ("bắt đầu thiết kế Discovery") start it after the MVP. All blueprint privacy rules still apply.

## 2. Blueprint and owner references

- §1: "No public discovery, payments, physical court inventory or singles optimization in the first release." → this is post-MVP work.
- §3: anyone may view "public session page (time, venue, number of courts, basic status)". The list shows the same kind of facts and nothing more.
- §13 / privacy rule: the public answer must not contain "names, bands, attendance/match IDs, roster, guest tokens".
- §16: every fetch has loading / empty / success / error; status text + colour; ≥ 44 px targets; works from 320 px.
- Owner 2026-11-17, L-18: "Discovery list: all open play sessions in Ho Chi Minh City, filter by area, level, price, travel distance (like hotel booking)".
- Owner 2026-11-18, L-21: location "used only to sort/filter, not stored".
- Owner 2026-12-01: list first, map next; host opts in per game (default off); fixed venue list; filters date/time, area, price + format, distance.

## 3. API contract

### 3.1 `GET /api/v1/public/games` — the list (new)

| Item | Value |
|---|---|
| Caller | anyone |
| Identity source | none |
| Access check | none; the query itself selects only `listed = true AND state = 'OPEN' AND venue.active AND ends_at > now` (games at an inactive venue are not listed; owner 2026-12-01) |
| Request | query parameters, all optional: `date` (`YYYY-MM-DD`, Ho Chi Minh City day, from today to today + 13); `from` (`HH:mm`, needs `date`); `area` (repeatable, up to 10, each ≤ 60 chars); `format` (`SINGLES` \| `DOUBLES`); `maxPriceVnd` (0 – 10 000 000) |
| Response | `200` `{"games": [ListedGame…], "more": boolean}` — at most 100 games, soonest `startsAt` first, then `publicCode`; `more = true` if more matched |
| `ListedGame` | `publicCode`, `title`, `venue {name, area, address, latitude, longitude}`, `startsAt`, `endsAt`, `courtCount`, `matchFormat`, `minSets`, `pricePerPerson` (same shape as the public game page) |
| Allowed response keys | exactly the fields above. **No** `gameId`, host, player names, counts of players, bands, attendance or match data |
| Errors | `400 VALIDATION_FAILED` (bad date / time / format / price / too many areas); `503 SERVICE_UNAVAILABLE` |

Filter rules (server):

- No `date`: games with `ends_at > now` and `starts_at < now + 7 days`.
- `date = D`: games with `starts_at < end of D` and `ends_at > max(now, start of D)` — a game already running today still shows (walk-ins can still join).
- `from = T`: additionally `starts_at >= D T`.
- `area`: venue area in the given set.
- `format`: equal.
- `maxPriceVnd = X`: a game matches if it has no price set, or if any price line's lower bound is ≤ X (gender is not stored, OD-18, so either line counts). Cards without a price say "Price not set".
- Day and time are in `Asia/Ho_Chi_Minh` (injected `Clock`; zone constant).

### 3.2 `GET /api/v1/public/venues` — venue list (new)

| Item | Value |
|---|---|
| Caller | anyone (venues are public places) |
| Response | `200` `{"venues": [{venueId, name, area, address, latitude, longitude}], "areas": [string…]}` — active venues sorted by name; `areas` = distinct areas sorted |
| Used by | the area filter and the Create game venue picker |
| Errors | `503 SERVICE_UNAVAILABLE` |

### 3.3 `POST /api/v1/games` — Create game (changed)

Two new optional fields:

- `venueId` (UUID): a venue from the list. When given, the stored `venue` text is set to the venue's name (the public game page keeps working unchanged). `venue` may then be omitted.
- `listed` (boolean, default `false`): needs `venueId` → otherwise `400 VALIDATION_FAILED`.

Unknown or inactive `venueId` → `400 VALIDATION_FAILED`. All existing rules stay.

### 3.4 `PATCH /api/v1/host/games/{gameId}/listing` — turn listing on / off (new, host only)

| Item | Value |
|---|---|
| Caller | this game's host |
| Identity source | identity token v2 (`aud` + method + path), `AccessPolicy.requireHost` |
| Request | `{"listed": true\|false}` (JSON only, CSRF) |
| Response | `200 {"listed": boolean}` |
| Errors | `401` no account; `403 FORBIDDEN` not the host; `404 NOT_FOUND` unknown game; `409 STATE_CONFLICT` game not `OPEN`; `400 VALIDATION_FAILED` `listed = true` on a game without a venue from the list, or whose venue is inactive (owner 2026-12-01; `listed = false` stays allowed while OPEN) |

Host board answer gets `listed` and `venueFromList` (booleans) so the toggle can show its state (host audience only).

Gateway route table: `public-games-list` (GET `/api/v1/public/games`, PUBLIC — exact path, distinct from `/api/v1/public/games/*`), `public-venues` (GET, PUBLIC), `host-game-listing` (PATCH `/api/v1/host/games/*/listing`, ACCOUNT → playmatch). No new internal route.

## 4. Data and transactions

New migration in playmatch-service: `V3__venue_and_listing.sql` (new file; V1 / V2 untouched).

- Table `venue`: `id UUID PK`, `name VARCHAR(120) NOT NULL`, `address VARCHAR(200) NOT NULL`, `area VARCHAR(60) NOT NULL`, `latitude NUMERIC(8,6) NOT NULL CHECK (-90..90)`, `longitude NUMERIC(9,6) NOT NULL CHECK (-180..180)`, `active BOOLEAN NOT NULL DEFAULT true`, `UNIQUE (name, address)`.
- `game`: `venue_id UUID NULL REFERENCES venue(id)` (same schema, allowed), `listed BOOLEAN NOT NULL DEFAULT false`, `CHECK (NOT listed OR venue_id IS NOT NULL)`.
- Index for the list: `(listed, state, starts_at)` partial `WHERE listed`.
- Venue rows: from the owner's list (OD-27), inserted by the same or a later migration. Tests use `TestData` builders only.
- Existing games: `listed = false`, `venue_id = NULL` → never listed until the host chooses.

Transactions: Create game stays one transaction (venue read + game insert). Listing toggle: one `@Transactional` method, game row `FOR UPDATE`, state check, update. The list and venue reads are read-only queries.

## 5. Domain rules

- Listing is the host's choice per game; default off; only with a venue from the list; only while `OPEN`. A closed game drops out of the list by the query rule anyway.
- Who can see a listed game: anyone. Listing a game means anyone can open its public page and check in as a guest; the host still approves every guest (§11, unchanged). The checkbox hint says so (copy table).
- Distance: computed in the browser from the visitor's location and the venue coordinates; the server never gets the location. Without location, the list is sorted by time and the distance filter is disabled with its hint.
- "Level" from L-18 is not a filter: a game has no level today. → later (needs a product decision on what a game's level is).

## 6. Backend components

| File | New/changed | Pattern | Notes |
|---|---|---|---|
| `playmatch/.../db/migration/V3__venue_and_listing.sql` | new | Flyway | §4 |
| `playmatch/.../discovery/ListedGameQuery.java` | new | `*Query` (`JdbcClient`, text block, named params) | builds the WHERE from the filter value object; only allowlisted columns |
| `playmatch/.../discovery/DiscoveryFilter.java` | new | value object | parses + validates query params; zone `Asia/Ho_Chi_Minh` |
| `playmatch/.../discovery/PublicGameListController.java` | new | thin controller | `GET /api/v1/public/games` |
| `playmatch/.../discovery/PublicGameListResponse.java`, `ListedGame.java` | new | response records (public audience only) | |
| `playmatch/.../venue/VenueQuery.java`, `PublicVenueController.java`, `PublicVenueResponse.java` | new | query + thin controller | |
| `playmatch/.../game/CreateGameRequest.java`, `GameService.java`, `Game.java` | changed | | `venueId`, `listed` |
| `playmatch/.../game/GameListingService.java`, `HostGameListingController.java`, `SetListingRequest.java`, `HostListingResponse.java` | new | command service + thin controller | `requireHost`, `FOR UPDATE` |
| `playmatch/.../board/HostBoardQuery.java` + response | changed | | `listed`, `venueFromList` |
| `gateway/.../routing/GatewayRouteTable.java` | changed | route table | three routes (§3) |
| Tests | new | `*IT`, `AccessMatrixIT`, `GatewayAccessMatrixIT`, `JsonAllowlist`, `TestData` venue builder | §9 |

## 7. Frontend

- Routes: `/games` (new, public) → `features/discovery/FindGamePage.tsx`; home page gets a "Find a game" link (new copy).
- Data: `api/discovery.ts` (`listGames(filter)`, `listVenues()`), types `ListedGame`, `Venue` in `api/types.ts`.
- Filters (`features/discovery/FilterPanel.tsx`): day chips (Today, Tomorrow, then a date input), start-after select (Any time, 06:00 … 21:00 by hour), area checkboxes (from `/public/venues` `areas`), format segmented control (Any, Singles, Doubles), highest price select (Any, 50 000, 75 000, 100 000, 150 000 VND), distance select (Any distance, 3 km, 5 km, 10 km; disabled until location is on). Filters live in the URL query (shareable, back button works); every change re-fetches (`useAsync`), distance filter / sort are applied locally.
- "Use my location": `navigator.geolocation.getCurrentPosition` only after the visitor taps the button; denied / unavailable → hint text, list still works. The position stays in page state only (not in the URL, not in storage).
- Card (`features/discovery/GameCard.tsx`): title, venue name · area, day + time range, "Singles" / "Doubles", "At least N sets per player", price lines (existing public-page formatting), distance "1.2 km away" when known; the whole card is one link to `/g/:publicCode`.
- States: loading; empty ("No games match these filters." + "Clear filters"); error (existing error copy + "Try again"); `more = true` → "Showing the first 100 games. Narrow the filters to see more."
- Create game: venue field becomes a picker (venues by area) with an "Other venue" option that keeps today's free-text field; checkbox "Show in Discovery" + hint, enabled only with a venue from the list.
- Host board `GameStrip`: "Shown in Discovery" switch (button with `aria-pressed`) when the game has a venue from the list; saving / conflict states via `useMutation`.
- Layout: one column under 768 px with filters in a collapsible "Filters" section above the list; 768 px+ filters in a left column, cards in a grid. Works from 320 px.
- Pure helpers with Vitest: `lib/distance.ts` (haversine km, rounding), `features/discovery/filters.ts` (URL ⇄ filter, local distance filter / sort).

### Copy (all NEW, need owner approval)

| Key | Text |
|---|---|
| `home.findGame` | Find a game |
| `discovery.title` | Find a game |
| `discovery.intro` | Open walk-in games in Ho Chi Minh City. Pick one to see the details and join. |
| `discovery.filters` | Filters |
| `discovery.day` / `today` / `tomorrow` / `pickDay` | Day · Today · Tomorrow · Pick a day |
| `discovery.startsAfter` / `anyTime` | Starts after · Any time |
| `discovery.area` | Area |
| `discovery.format` / `any` / `singles` / `doubles` | Format · Any · Singles · Doubles |
| `discovery.maxPrice` / `anyPrice` | Highest price per person · Any price |
| `discovery.distance` / `anyDistance` / `withinKm(n)` | Distance · Any distance · Within {n} km |
| `discovery.useLocation` | Use my location |
| `discovery.locationHint` | Your location stays on this device. It is only used to sort by distance. |
| `discovery.locationDenied` | Location is off. You can still filter by area. |
| `discovery.kmAway(n)` | {n} km away |
| `discovery.priceNotSet` | Price not set |
| `discovery.empty` | No games match these filters. |
| `discovery.clear` | Clear filters |
| `discovery.more` | Showing the first 100 games. Narrow the filters to see more. |
| `createGame.venueFromList` / `otherVenue` | Venue · Other venue (not in the list) |
| `createGame.venueName` | Venue name (label of the free-text field when the picker is shown; with no picker the field keeps `createGame.venueLabel` "Venue") — owner 2026-12-01 |
| `createGame.listed` | Show in Discovery |
| `createGame.listedHint` | Anyone can find this game and ask to join. You still approve every player. |
| `createGame.listedNeedsVenue` | Pick a venue from the list to show this game in Discovery. |
| `hostBoard.listed` / `listedOn` / `listedOff` | Shown in Discovery · On · Off |

## 8. Security and privacy checklist

- [x] List and venue routes need no identity and return only allowlisted public fields (no `gameId`, host, names, counts, bands, attendance, matches, tokens).
- [x] Only games the host chose to list appear; default off; existing games unlisted.
- [x] Visitor location never leaves the browser; not in URL, logs or storage.
- [x] Listing toggle: identity token v2 + `AccessPolicy.requireHost`; CSRF on; JSON only.
- [x] Query parameters validated (sizes, ranges); SQL with named parameters only; at most 100 rows.
- [x] Gateway logs method, path, status, time only (no query string) — unchanged.
- [ ] Rate limit for the public list: not added (cheap read, local pilot); revisit before a public deployment (pre-deployment gate).

## 9. Test plan (draft; full Given / When / Then at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | only `listed` + `OPEN` + not ended games are returned; unlisted, closed and ended ones are not | IT (playmatch) |
| TC-02 | AC-01 | each filter: day window incl. a running game today, `from`, area set, format, max price (no price → included; either line's lower bound) | IT |
| TC-03 | AC-01 | sort by start then code; cap 100 + `more` | IT |
| TC-04 | AC-02 | `JsonAllowlist` on the list and venue answers | IT |
| TC-05 | AC-03 | bad query parameters → 400 each | IT |
| TC-06 | AC-04 | Create game with `venueId` stores the venue name; `listed` without venue → 400; unknown venue → 400; default not listed | IT |
| TC-07 | AC-05 | listing toggle: host 200; other account 403; guest / anonymous 401; closed game 409 (row unchanged); no venue → 400 | IT + `AccessMatrixIT` + `GatewayAccessMatrixIT` |
| TC-08 | AC-01 | gateway routes: `/public/games` (list) vs `/public/games/{code}` (one game) both answer | gateway IT |
| TC-09 | AC-06 | distance (haversine) and local distance filter / sort; URL ⇄ filters | Vitest |
| TC-10 | AC-06 | location denied → list still works, distance disabled with hint | Vitest / browser |
| TC-11 | all | browser check: filters, empty, 320 / 768 / 1280 px, keyboard, card opens the public page | headless browser |
| TC-12 | AC-02 | schema boundary test still passes (venue stays in `playmatch`) | IT |

## 10. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 (OD-27) | Where do the real venue rows come from? I must not invent venues or coordinates (hard rule 1). | (a) owner sends 5–15 venues: name, address, area, coordinates copied from Google Maps; Claude adds them in a migration · (b) start with 3 clearly fake "Demo venue" rows at coordinates the owner picks, real list later · (c) host adds a new venue themselves (needs moderation, later) | **(a)**, with (b) for local demo until the list arrives |
| D-2 (OD-28) | What is an "area"? As far as I know (not verified) Vietnam removed the district level on 2025-07-01 and HCMC now has wards / communes directly, but people still say "Quận 1". | (a) familiar old district names ("District 1", "Bình Thạnh") as area labels · (b) the new official ward names · (c) both: "Ward X (old District Y)" | **(a)**: what players type and say; the label is plain text on the venue, easy to change |
| D-3 (OD-29) | Can the host turn the listing off / on after creating the game? | (a) yes, switch on the host board while open (route §3.4) · (b) only at creation | **(a)**: the host must be able to withdraw a public game |
| D-4 | Should ongoing games appear? | (a) yes, until they end · (b) only games not started yet | **(a)**: walk-ins join running games |
| D-5 | Price filter rule (gender not stored) | (a) any line's lower bound ≤ X; no price → shown · (b) both lines ≤ X; no price → hidden | **(a)** |
| D-6 | Default window without a day | (a) next 7 days, at most 100 · (b) today only | **(a)** |
| D-7 | Where the venue list lives | (a) `playmatch` schema (`venue` table next to `game`) · (b) a new `venue-service` | **(a)**: no new service; the map reuses it |
| D-8 | Copy table §7 | approve as written / change | approve |

## 11. Out of scope

- Map view → F23 (Game map), backlog L-14, L-22.
- "Games within 3 km" on the home page → L-21 (can reuse this list later).
- Level filter → needs a product decision on a game's level (later).
- Host name, group name, slots left on the card → L-23 (privacy decision).
- Join request flow, chat, call → L-24, L-16, L-15.
- Hosts adding venues, venue moderation, venue photos → later (storage, L-13).
- Rate limiting of public reads → pre-deployment gate.
