# F23 design — Game map

Status: `APPROVED` (2026-12-02, by owner: D-1 (a) Leaflet only, D-2 (a) OpenStreetMap tiles, D-3 (a), D-4 (a), list / map switch, copy table as written; D-5: Claude creates clearly fake demo venues in Ho Chi Minh City)

Branch (suggested): `feature/game-map`, from `main` (`4a7a568`).

## 1. Summary

Today the "Find a game" page (`/games`, F22) shows listed games as a list of cards. Each game already carries its venue's coordinates.

After this feature:

- **List / Map switch on the same page.** `/games` gets a two-button switch "List · Map". The choice is kept in the URL (`view=map`), next to the filters, so a map link can be shared and the back button works.
- **Same data, same filters.** The map shows exactly the games of the list answer (`GET /api/v1/public/games`, unchanged) with the same filters. No new route, no backend change.
- **One point per venue.** Games are grouped by venue (same latitude and longitude). A point shows the number of games at that venue. Tapping it opens a summary panel under the map with the existing game cards of that venue; a card opens the public game page as today.
- **Map tiles from an outside server.** The map background comes from a tile server (decision D-2). This is the first time the app loads content from a third party: the tile server sees the visitor's IP address and which part of the city they look at.
- **The visitor's location still stays on the device.** "Use my location" works as in the list (distance on the cards, distance filter). The map draws a "You are here" dot but does **not** move or zoom to it by itself, so no map tiles around the visitor's home are requested because of the location (decision D-4).
- **The list stays the accessible way.** The map is an extra view; everything on the map can also be done from the list by keyboard and screen reader.

New pieces: one map component in `features/discovery/`, one pure helper `groupByVenue` (Vitest), one new npm package (map library, D-1). Reused: `listGames`, `filters.ts`, `applyDistance`, `GameCard`, `FilterPanel`, `useAsync`.

Not a blueprint MVP feature (§1: "No public discovery … in the first release"); post-MVP by owner direction (L-14, 2026-11-17; S07 order 2026-12-01). All blueprint privacy rules still apply.

## 2. Blueprint and owner references

- §1: "No public discovery, payments, physical court inventory or singles optimization in the first release." → post-MVP work.
- §3: anyone may view "public session page (time, venue, number of courts, basic status)". The map shows no more than the list.
- §13 / privacy rule: public answers must not contain "names, bands, attendance/match IDs, roster, guest tokens". The map adds no field.
- §16: loading / empty / success / error for every fetch; status as text, not colour alone; ≥ 44 px targets; works from 320 px; "works without drag-and-drop" (conventions).
- §7: "Store only necessary personal data." → location never stored or sent (F22 rule kept).
- Owner 2026-11-17, L-14: "venues with open play sessions as points on a map, like Google Maps; tapping one shows a summary (group name, price, minimum sets, level, time); real-time updates of courts/people".
- Owner 2026-11-18, L-21: location "used only to sort/filter, not stored".
- OSM Foundation tile usage policy (read 2026-12-02, operations.osmfoundation.org/policies/tiles/): "Browsers are expected to send a valid `Referer` header." · "Do not set a restrictive Referrer-Policy that prevents the `Referer` header being sent on requests to tile.openstreetmap.org." · "Show OpenStreetMap licence attribution clearly on the map" · "Bulk download ('scrape') tiles or offer prefetch features" is prohibited · "Offline use is not permitted" · "We may block access, without notice."

## 3. API contract

No new or changed route. The map reads `GET /api/v1/public/games` exactly as F22 designed it (fields, filters, 100-game cap, `more` flag).

| Item | Value |
|---|---|
| Route | `GET /api/v1/public/games` (F22, unchanged) |
| Caller | anyone |
| Fields the map uses | `publicCode`, `title`, `venue {name, area, address, latitude, longitude}`, `startsAt`, `endsAt`, `matchFormat`, `minSets`, `pricePerPerson` (all already public) |
| Allowed response keys | unchanged F22 allowlist (`JsonAllowlist` test stays as is) |

Outside request (new, browser → tile server): `GET https://<tile host>/{z}/{x}/{y}.png`. Sends: IP address, browser User-Agent, the Referer chosen in D-3, the tile coordinates (= the part of the map in view). Sends **no** FairCourt data: no game, no venue id, no cookie of ours (other origin).

## 4. Data and transactions

None. No table, migration, transaction or backend code changes.

Note: the map is empty until venue rows exist. F22 seeds no venues (OD-27: real list from the owner, demo points meanwhile; none given yet). See D-5.

## 5. Domain rules

- **Which games:** exactly the list answer for the current filters (listed, open, not ended, active venue; F22 server rules). Distance filter applied locally as in the list (`applyDistance`).
- **Grouping:** games with the same `latitude` + `longitude` form one point. Point label = venue name + "N games". Order inside a point: the list's order (time, or distance when location is on).
- **Start view:** fit the map to all points of the current answer (with padding; a single point → fixed street zoom). No points → Ho Chi Minh City centre at city zoom and the existing empty message ("No games match these filters." + "Clear filters").
- **Location:** "Use my location" adds a dot labelled "You are here" if the position is inside the current view; the map does not pan or zoom to it (D-4). Location is not in the URL, not stored, not sent to our server (F22 rule).
- **Cap:** `more = true` → the existing "Showing the first 100 games …" message shows under the map too.
- **No prefetch / offline:** only the tiles of the visible map are loaded (library default); no tile download for offline use (OSM policy, if D-2 = OSM).
- **No real time:** the map loads once per filter change like the list; no polling.

## 6. Backend components

None.

## 7. Frontend

- **Route and data:** `/games` (unchanged route); new URL parameter `view` (`list` default, `map`). `filters.ts`: `view` read / written with the other parameters; invalid value → list. Same `useAsync(listGames)` call as today — switching view does not fetch again.
- **Components:**
  - `features/discovery/ViewSwitch.tsx`: two `<button aria-pressed>` "List" / "Map", ≥ 44 px.
  - `features/discovery/GameMap.tsx`: the only file that imports the map library (D-1). Creates the map in a `useEffect`, removes it on unmount. Markers are our own HTML markers styled with tokens (no image files, no raw hex; selected point has a thicker outline + text, not colour alone). Each marker is a focusable button with an accessible name ("<venue>, N games"). Attribution always visible bottom-right. Zoom buttons from the library; scroll-wheel zoom only after the map is focused/clicked (so the page still scrolls).
  - `features/discovery/VenueGames.tsx`: summary panel under the map: venue name · area · address, then the `GameCard`s of that venue (reused, unchanged), and a "Close" button. Focus moves to the panel heading when opened.
  - `features/discovery/mapGroups.ts`: pure `groupByVenue(views)` → `[{ venue, games }]`, stable order.
- **States:** loading (map area shows the existing "Loading…" text, no map yet); empty (city view + empty message); success; error (existing `ErrorBanner` + retry). Tiles that fail to load → map background stays grey; points and cards still work; the list switch stays available.
- **Layout:** under 768 px: switch above the results; map full width, height about 60 % of the screen (min 320 px); summary panel below the map. 768 px+: filters stay in the left column; map fills the right column (height about 560 px), panel below it. Works from 320 px; no horizontal scroll; the map never traps the page scroll on touch (two-finger pan is the library's touch behaviour — to verify in the browser check).
- **Pure helpers with Vitest:** `groupByVenue`, `view` URL parsing.
- **index.html** has `<meta name="referrer" content="no-referrer">` (password reset, OWASP). If D-2 = OSM, the OSM policy forbids that for its tile requests; the tile layer then sets its own referrer policy on the tile images only (D-3). Library support for a per-tile referrer policy: checked 2026-12-02 in the Leaflet 1.9.4 source (`TileLayer` option `referrerPolicy`).

### Copy (all NEW, need owner approval)

| Key | Text |
|---|---|
| `discovery.viewList` | List |
| `discovery.viewMap` | Map |
| `discovery.viewLabel` | Show games as |
| `discovery.gamesAt(n)` | {n} game / {n} games |
| `discovery.markerLabel(venue, n)` | {venue}, {n} game(s) |
| `discovery.youAreHere` | You are here |
| `discovery.closeVenue` | Close |
| `discovery.mapHint` | Tap a point to see the games at that venue. |
| `discovery.mapA11y` | The map shows the same games as the list. |
| attribution (if D-2 = OSM) | © OpenStreetMap contributors (link to openstreetmap.org/copyright; licence text, not our copy) |

## 8. Security and privacy checklist

- [x] No new route; public fields only (F22 allowlist unchanged).
- [x] Visitor location: not sent to our server, not in URL, not stored; map does not pan to it, so tile requests do not follow the visitor's position (D-4).
- [x] New third-party data flow: tile server gets IP, User-Agent, Referer (origin only, D-3) and viewed map area. Approved by the owner 2026-12-02 (D-2 / OD-31 a); pre-deployment gate noted in `CLAUDE.md` (a public deployment needs a tile provider whose terms allow it, or own tiles).
- [x] No FairCourt cookie reaches the tile server (other origin; `fc_sid` is host-only).
- [x] Referrer change limited to tile images (origin only); the rest of the app keeps `no-referrer`, so reset-password URLs never leak (OWASP Forgot Password).
- [x] No API key in the frontend (if D-2 = OSM).
- [x] New npm package: licence and version shown to the owner before pinning (D-1).

## 9. Test plan (draft; full Given / When / Then at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | `groupByVenue`: same coordinates → one group; order kept; empty input → empty | Vitest |
| TC-02 | AC-01 | `view` parameter: `map` / `list` / missing / invalid; written back with the other filters | Vitest |
| TC-03 | AC-01 | browser: listed games appear as points at their venues; tapping one shows its cards; a card opens `/g/:publicCode` | headless browser |
| TC-04 | AC-01 | browser: filter change updates the points; empty filter result → city view + empty message | headless browser |
| TC-05 | AC-02 | network check: the page makes no new call to `/api` (only `/public/games`, `/public/venues`); `JsonAllowlist` for the list stays green | headless browser + existing IT |
| TC-06 | AC-03 | location on: dot shown, map view unchanged (no pan / zoom), no `/api` request contains coordinates | headless browser (mocked geolocation) |
| TC-07 | AC-04 | tile requests carry at most the origin as Referer; other requests keep `no-referrer`; attribution visible at 320 px | headless browser |
| TC-08 | AC-05 | keyboard: switch, markers, panel, close reachable; focus moves to the panel; 320 / 768 / 1280 px, no horizontal scroll | headless browser |
| TC-09 | AC-05 | tiles blocked (offline tile host) → points and cards still work | headless browser |
| TC-10 | all | pre-commit pipeline + E2E smoke still green | pipeline |

## 10. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 (OD-30) | Map library (new npm package) | (a) **Leaflet** `leaflet` 1.9.4 (npm latest, published 2023-05-18, BSD-2-Clause, no dependencies) + `@types/leaflet` 1.9.23 dev (MIT), used directly in one component · (b) Leaflet + `react-leaflet` 5.0.0 (peer React ^19, licence Hippocratic-2.1, a non-OSI licence) · (c) `maplibre-gl` 6.20.0 (BSD-3-Clause, vector maps, heavier, needs a vector tile source + style) · (d) no library: simple drawing of points without a street map | **(a)**: small, raster tiles fit any provider, no extra React wrapper or unusual licence |
| D-2 (OD-31) | Tile provider (where the map background comes from) | (a) **OpenStreetMap standard tiles** (`tile.openstreetmap.org`): free, no key, attribution required, light use only, may block without notice · (b) commercial provider with a free tier (MapTiler, Stadia, Carto …): needs an account and an API key visible in the browser · (c) own tiles (download a Ho Chi Minh City extract and serve it from our stack): no third party, but a big file and more setup | **(a) for local and pilot use**, with a pre-deployment gate to move to (b) or (c) before a public launch |
| D-3 | Referer on tile requests (OSM requires one; our page sends none) | (a) tile images only send the origin (`strict-origin-when-cross-origin`); everything else keeps `no-referrer` · (b) drop `no-referrer` for the whole app | **(a)**: keeps the password-reset protection |
| D-4 | Should the map jump to the visitor's position after "Use my location"? | (a) no: show the dot only, the visitor pans themselves · (b) yes, centre on the visitor (tile requests then reveal the area around them to the tile server) | **(a)**: matches "Your location stays on this device" |
| D-5 | Venue rows for seeing the map locally (none exist: OD-27 list not sent yet) | (a) owner sends the real list or demo points now; Claude adds them (migration for real rows, demo seeder for fake ones) · (b) build with test data only; the local map stays empty until the list arrives | **(a)**, else (b) with the browser check on test data. **Owner 2026-12-02: Claude creates the values in Ho Chi Minh City** → clearly fake demo venues only (name "Demo venue …", address "Demo address, not a real venue", familiar district names per OD-28), at approximate points Claude picks inside those districts (coordinates not verified against a map), added by the local demo seeder only, never by a migration; real venues still come from the owner (OD-27 a). Exact rows shown at Gate 2 |
| D-6 | Copy table §7 | approve as written / change | approve |

## 11. Out of scope

- Real-time court / people updates on the map → L-14 (needs Kafka / WebSocket).
- Group name, level, host on the summary → L-23 (privacy decision), level has no data yet.
- "Find courts near you" from the home page → L-22, L-21.
- Clustering of many nearby points (extra plugin) → only if more than ~100 venues; later.
- Directions / open in Google Maps → not requested.
- Animations → L-25. Call / chat / join request → L-15, L-16, L-24.
- Own tile server → only if chosen in D-2.
