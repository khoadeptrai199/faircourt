# F22 implementation — Game list with filters

Design: [design.md](design.md) (`APPROVED` 2026-12-01)

Branch: `feature/game-list`, from `main` (`3d57f03`).

## Tasks (in order; backend first, then its frontend)

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-04 | **Migration + demo venues.** playmatch `V3__venue_and_listing.sql`: table `venue` (design §4), `game.venue_id UUID NULL REFERENCES venue(id)`, `game.listed BOOLEAN NOT NULL DEFAULT false`, `CHECK (NOT listed OR venue_id IS NOT NULL)`, partial index `(state, starts_at) WHERE listed`. No venue rows in the migration. Demo venues (OD-27 b) go into `seed/LocalDemoSeeder` (local only, idempotent), named "Demo venue 1…3", at the points the owner gives; if no points are given before T01, the seeder adds none and this is recorded. The real list (OD-27 a) comes later as a new migration. | `TODO` |
| T02 | AC-01…AC-03 | **Public list + venues (playmatch).** Package `com.faircourt.playmatch.discovery`: `DiscoveryFilter` (parse + validate query params, zone `Asia/Ho_Chi_Minh`, injected `Clock`), `ListedGameQuery` (`JdbcClient`, text block, named params, allowlisted columns, limit 101 → `more`), `ListedGame`, `PublicGameListResponse`, `PublicGameListController` (`GET /api/v1/public/games`). Package `venue`: `VenueQuery`, `PublicVenueResponse`, `PublicVenueController` (`GET /api/v1/public/venues`). | `TODO` |
| T03 | AC-04 | **Create game.** `CreateGameRequest` + `venueId`, `listed`; `GameService`: load an active venue (400 if unknown / inactive), store `venue` = venue name, `venue_id`, `listed` (400 if `listed` without `venueId`); `venue` text optional when `venueId` is given. | `TODO` |
| T04 | AC-05 | **Listing switch.** `game/GameListingService` (`@Transactional`, game row `FOR UPDATE`, `AccessPolicy.requireHost`, `OPEN` check → 409, no venue → 400), `HostGameListingController` (`PATCH /api/v1/host/games/{gameId}/listing`, JSON only), `SetListingRequest`, `HostListingResponse`. `HostBoardQuery` / `HostBoardResponse` + `listed`, `venueFromList`. Identity token v2 audience / method / path as for the other host routes. | `TODO` |
| T05 | AC-01, AC-05 | **Gateway.** `GatewayRouteTable`: `public-games-list` (GET exact `/api/v1/public/games`, PUBLIC), `public-venues` (GET `/api/v1/public/venues`, PUBLIC), `host-game-listing` (PATCH `/api/v1/host/games/*/listing`, ACCOUNT, CSRF on) → playmatch. Request body limit entry for the PATCH like the other host writes. | `TODO` |
| T06 | AC-06 | **Frontend Find a game.** `api/types.ts` (`ListedGame`, `PublicGameList`, `Venue`, `VenueList`), `api/discovery.ts` (`listGames`, `listVenues`), `lib/distance.ts`, `features/discovery/filters.ts` (URL ⇄ filter, local distance filter / sort), `FindGamePage.tsx`, `FilterPanel.tsx`, `GameCard.tsx`; route `/games` in `routes/AppRoutes.tsx`; "Find a game" link on `HomePage`; copy keys from design §7 in `copy/en.ts`. | `TODO` |
| T07 | AC-04, AC-05 | **Frontend host side.** `CreateGamePage` / `gameForm.ts`: venue picker (from `listVenues`) with "Other venue (not in the list)" keeping the free-text field; "Show in Discovery" checkbox + hint, enabled only with a venue from the list. `api/host.ts` `setListing`; host board `GameStrip`: "Shown in Discovery" switch (`aria-pressed`, `useMutation`, conflict → board refresh). | `TODO` |
| T08 | all | **Validate + review.** Frontend format; `bash scripts/precommit.sh` (WSL, stack up); rebuild playmatch-service + gateway; E2E smoke `-Pe2e` still green; browser check (TC-20) with the headless Chrome scratch script; fresh-session `flow-reviewer`, `scope-guardian`, `privacy-reviewer`; fixes; `review.md`; `.claude/flow/maps/index.md` (new package, routes, migration); `API Document/` entries for the three routes. | `TODO` |

## Test cases

Fixtures: a host account `H`, another account `O`, a guest `G` of game `A`, anonymous `N`. Venues `V1` (area "District 1", 10.776, 106.700), `V2` (area "Bình Thạnh", 10.804, 106.714), `V3` inactive. Clock fixed at 2026-12-01 09:00 Asia/Ho_Chi_Minh (02:00Z). Test coordinates are test data only, not real venue facts.

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | IT `PublicGameListIT` | listed OPEN game at V1 today 18:00–20:00; unlisted OPEN game; listed CLOSED game; listed game that ended yesterday | `GET /api/v1/public/games` | `200`; only the first game; `more = false` | design §3.1 |
| TC-02 | AC-01 | IT | listed games today 07:00–10:00 (running), today 18:00, tomorrow 18:00, in 8 days | no `date` | running, today 18:00, tomorrow — not the 8-day one; order by `startsAt` | §3.1 default window, D-4, D-6 |
| TC-03 | AC-01 | IT | same games | `date=2026-12-02` | only tomorrow's | §3.1 day rule |
| TC-04 | AC-01 | IT | today 07:00 (running) and 18:00 | `date=2026-12-01&from=12:00` | only 18:00 | §3.1 `from` |
| TC-05 | AC-01 | IT | games at V1 and V2 | `area=District 1` ; then `area=District 1&area=Bình Thạnh` | first: V1 only; second: both | §3.1 area |
| TC-06 | AC-01 | IT | singles and doubles games | `format=SINGLES` | singles only | §3.1 format |
| TC-07 | AC-01 | IT | game A no price; B men 75–85k / women 65–75k; C men 120–150k / women 110–140k | `maxPriceVnd=70000` | A and B, not C | D-5 |
| TC-08 | AC-01 | IT | 101 listed games in the window | list | 100 games, `more = true`; same start time → ordered by `publicCode` | §3.1 cap |
| TC-09 | AC-02 | IT | TC-01 data | list; `GET /api/v1/public/venues` | `JsonAllowlist`: list keys exactly `games[].{publicCode,title,venue{name,area,address,latitude,longitude},startsAt,endsAt,courtCount,matchFormat,minSets,pricePerPerson}`, `more`; venues `venues[].{venueId,name,area,address,latitude,longitude}`, `areas`; no `gameId`, host, names, counts | §3.1, §3.2, privacy-auth |
| TC-10 | AC-02 | IT | V1, V2 active, V3 inactive | venues | V1, V2 by name; `areas = ["Bình Thạnh","District 1"]` sorted; V3 absent | §3.2 |
| TC-11 | AC-03 | IT | — | `date=2026-13-01`, `date` 14 days ahead, `from=25:00`, `from` without `date`, `format=TRIPLES`, `maxPriceVnd=-1`, `maxPriceVnd=10000001`, 11 `area` values, one `area` of 61 chars | `400 VALIDATION_FAILED` each, error body shape | §3.1 errors |
| TC-12 | AC-04 | IT `CreateGameIT` | host `H` | create with `venueId=V1`, `listed=true`, no `venue` text | `201`; row `venue = V1 name`, `venue_id = V1`, `listed = true`; game in the list | §3.3 |
| TC-13 | AC-04 | IT | host `H` | create without `listed` | `listed = false`; not in the list | owner: default off |
| TC-14 | AC-04 | IT | host `H` | `listed=true` without `venueId`; unknown `venueId`; `venueId = V3` (inactive) | `400` each; game row count unchanged | §3.3 |
| TC-15 | AC-04 | IT | host `H` | old body (free-text `venue`, no new fields) | `201` as before; `venue_id NULL`, `listed = false` | backward compatible |
| TC-16 | AC-05 | IT `GameListingIT` | game at V1, unlisted, host `H` | `H` PATCH `{"listed":true}` then `{"listed":false}` | `200 {"listed":true}` then `{"listed":false}`; list shows it then not | §3.4 |
| TC-17 | AC-05 | IT + `PlaymatchServiceAccessIT` rows | same game | PATCH as `O`; as guest `G`; without identity token | `403`; `401`; `401`; row unchanged | §3.4, privacy-auth |
| TC-18 | AC-05 | IT | game CLOSED; game without venue from the list; unknown game | `H` PATCH `listed=true` | `409 STATE_CONFLICT` (row unchanged); `400`; `404` | §3.4, conventions (409 + row check) |
| TC-19 | AC-05 | IT `HostBoardIT` | listed game at V1; game with free-text venue | host board | `listed` / `venueFromList` true / true and false / false | §3.4 |
| TC-20 | AC-01, AC-05 | gateway `GatewayAccessMatrixIT` + route IT | stub playmatch | `GET /public/games` and `/public/games/{code}` anonymous; `GET /public/venues` anonymous; `PATCH /host/games/{id}/listing` anonymous / guest / account without CSRF / account with CSRF | list and one-game routes both reach the stub with the right path; PATCH: 401, 401, 403 CSRF, forwarded with identity token (`aud` playmatch, method, path) | §3.4, AD-14 |
| TC-21 | AC-02 | `SchemaBoundaryTest` | V3 migration | run | still passes (no other schema named) | conventions |
| TC-22 | AC-06 | Vitest `lib/distance.test.ts` | two known points (test values) | `distanceKm` | symmetric, 0 for same point, rounded to 0.1 km; a pair ~3.4 km apart within ±0.1 | haversine |
| TC-23 | AC-06 | Vitest `features/discovery/filters.test.ts` | — | URL → filter → URL; local filter "within 3 km" + sort by distance; no location → time order, distance ignored | round trip equal; filtered/sorted as expected | design §7 |
| TC-24 | AC-04 | Vitest `create-game/gameForm.test.ts` (new cases) | form values | "Show in Discovery" with "Other venue"; with a list venue | first: blocked with `createGame.listedNeedsVenue`; second: body has `venueId`, `listed: true`, no free-text venue | design §7 |
| TC-25 | AC-06 | browser check (headless Chrome scratch script, as for Responsive + accessibility polish) | stack with demo venues and two listed + one unlisted game | open `/games`; each filter; "Use my location" with a granted and a denied fake position (DevTools `Emulation.setGeolocationOverride`); 320 / 375 / 768 / 1280 px; Tab through filters and cards; open a card | only listed games; filters narrow; denied → hint, list works; no sideways scroll; focus visible; card opens `/g/:code`; no request carries the location (checked in the network log) | AC-06 |
| TC-26 | AC-05 | browser check | host board of a listed game | switch off, then on | label and `aria-pressed` change; the game leaves / returns to `/games` | AC-05 |
| TC-27 | all | pipeline + E2E | final tree | `bash scripts/precommit.sh`; E2E smoke `-Pe2e` | `PIPELINE OK`; 12/12 | regression |

## Files

| File | Added / changed | Task |
|---|---|---|
| `backend/services/playmatch-service/src/main/resources/db/migration/V3__venue_and_listing.sql` | added | T01 |
| `.../playmatch/seed/LocalDemoSeeder.java` | changed (demo venues, only if the owner gives points) | T01 |
| `.../playmatch/discovery/{DiscoveryFilter,ListedGameQuery,ListedGame,PublicGameListResponse,PublicGameListController}.java` | added | T02 |
| `.../playmatch/venue/{VenueQuery,PublicVenueResponse,PublicVenueController}.java` | added | T02 |
| `.../playmatch/game/{CreateGameRequest,GameService}.java` | changed | T03 |
| `.../playmatch/game/{GameListingService,HostGameListingController,SetListingRequest,HostListingResponse}.java` | added | T04 |
| `.../playmatch/board/{HostBoardQuery,HostBoardResponse}.java` | changed | T04 |
| `.../gateway/routing/GatewayRouteTable.java`, `.../gateway/account/RequestBodyLimitFilter.java` | changed | T05 |
| playmatch tests `PublicGameListIT`, `GameListingIT` (added); `CreateGameIT`, `HostBoardIT`, `PlaymatchServiceAccessIT` (changed); gateway `GatewayAccessMatrixIT` (changed) | | T02–T05 |
| `frontend/src/api/{types,discovery,host}.ts`, `lib/distance.ts`, `features/discovery/*`, `routes/AppRoutes.tsx`, `features/home/HomePage.tsx`, `features/create-game/*`, `features/host-board/GameStrip.tsx`, `copy/en.ts` + Vitest files | added / changed | T06, T07 |
| `API Document/` (three routes), `.claude/flow/maps/index.md`, this file, `review.md` | changed / added | T08 |

Deleted files: none.

## Commands executed

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-01 | Windows | `git switch -c feature/game-list` (from `main` `3d57f03`) | PASS |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 … AC-06 | — | `NOT VERIFIED` | not built yet |

## Deviations from the design

- none yet
