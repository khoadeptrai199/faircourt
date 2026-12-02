# F23 implementation — Game map

Design: [design.md](design.md) (`APPROVED` 2026-12-02)

Branch: `feature/game-map`, from an up-to-date `main` (fetch + fast-forward first).

## Tasks

Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | — | Pin `leaflet` 1.9.4 (dependency) and `@types/leaflet` 1.9.23 (dev dependency) in `frontend/package.json` with exact versions; update `package-lock.json` through `npm install` in the container; run `docker compose exec -T frontend npm install` for the running container (node_modules volume) | `DONE` (2026-12-02) |
| T02 | AC-01 | `features/discovery/filters.ts`: `view` (`'list' \| 'map'`) in `Filter`, read / written with the other URL parameters (`list` is the default and is not written); `clear` keeps the current view. New pure `features/discovery/mapGroups.ts` `groupByVenue`. Vitest for both | `DONE` (2026-12-02) |
| T03 | AC-01, AC-04, AC-05 | `features/discovery/GameMap.tsx`: Leaflet map created in `useEffect`, removed on unmount; OSM tile layer with `referrerPolicy: 'strict-origin-when-cross-origin'` and attribution; own `divIcon` markers (token colours, count as text, no image files) with accessible names and keyboard activation; fit to points, or Ho Chi Minh City centre when empty; scroll-wheel zoom only after the map is focused or clicked; "You are here" dot without pan or zoom. Imports `leaflet/dist/leaflet.css` | `DONE` (2026-12-02) |
| T04 | AC-01, AC-05 | `features/discovery/ViewSwitch.tsx` (two `aria-pressed` buttons) and `features/discovery/VenueGames.tsx` (venue name · area · address, reused `GameCard`s, Close; focus to its heading on open) | `DONE` (2026-12-02) |
| T05 | AC-01, AC-02, AC-03 | `features/discovery/FindGamePage.tsx`: switch; map view uses the same `games` answer and `applyDistance` (no second fetch); empty / error / loading / `more` states as the list; location dot from the same page state | `DONE` (2026-12-02) |
| T06 | — | `copy/en.ts`: the approved keys of design §7 only | `DONE` (2026-12-02) |
| T07 | D-5 | `LocalDemoSeeder`: separate idempotent step that inserts the 6 demo venues below on every local start (`ON CONFLICT (id) DO NOTHING`, ids `demoId("venue:<n>")`), independent of the demo game check, in the same transaction style; extend `PlaymatchSchemaIT` | `DONE` (2026-12-02) |
| T08 | all | Browser check (headless Chrome via CDP, script in the scratchpad, not committed): TC-08 … TC-16; then the pre-commit pipeline and the E2E smoke | `DONE` (2026-12-02) |
| T09 | — | Docs: this file (commands, evidence), feature README, board, sprint file; `API Document/` unchanged (no API change) — confirm | `DONE` (2026-12-02) |

### Demo venues (T07, owner 2026-12-02: "you create value in Ho Chi Minh City")

Clearly fake. Coordinates are **approximate points picked by Claude inside each district, not checked against a map** (hard rule 1); they only need to fall in the right part of the city for a local demo. Local profile only; never in a migration. Area labels follow OD-28 (familiar old district names).

| n | name | address | area | latitude | longitude |
|---|---|---|---|---|---|
| 1 | Demo venue 1 | Demo address, not a real venue | District 1 | 10.776900 | 106.700900 |
| 2 | Demo venue 2 | Demo address, not a real venue | District 3 | 10.783000 | 106.687000 |
| 3 | Demo venue 3 | Demo address, not a real venue | Bình Thạnh | 10.810600 | 106.709100 |
| 4 | Demo venue 4 | Demo address, not a real venue | Phú Nhuận | 10.799000 | 106.680000 |
| 5 | Demo venue 5 | Demo address, not a real venue | Tân Bình | 10.801500 | 106.652700 |
| 6 | Demo venue 6 | Demo address, not a real venue | District 7 | 10.734000 | 106.722000 |

The seeder adds venues only, no listed games (owner, Gate 2 G-1, 2026-12-02): to see points the host creates games at these venues with "Show in Discovery" on (the S07 demo flow).

Map defaults (T03): empty view centre = Demo venue 1's point (10.7769, 106.7009), zoom 12; single point zoom 15; fit padding 40 px; map max zoom 19 (OSM standard layer). Tile URL `https://tile.openstreetmap.org/{z}/{x}/{y}.png`. Checked 2026-12-02 in the Leaflet 1.9.4 source (`src/layer/tile/TileLayer.js`): the `referrerPolicy` option exists and sets `tile.referrerPolicy` when it is a string.

## Test cases

Oracle: `design` = design.md (approved), `F22` = game-list design, `OSM` = OSM tile usage policy quoted in design §2, `owner` = owner decision 2026-12-02.

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | Vitest | 3 views: A and C at the same lat/lng (Venue X), B at Venue Y, in order A, B, C | `groupByVenue` | 2 groups in first-seen order: X [A, C], Y [B]; game order inside a group kept | design §5 |
| TC-02 | AC-01 | Vitest | two venues with the same name but different coordinates | `groupByVenue` | 2 groups (grouping is by coordinates, not name) | design §5 |
| TC-03 | AC-01 | Vitest | empty list | `groupByVenue` | `[]` | design §5 |
| TC-04 | AC-01 | Vitest | URL `?view=map&format=DOUBLES` | `filterFromParams` | `view = 'map'`, `format = 'DOUBLES'` | design §7 |
| TC-05 | AC-01 | Vitest | URL without `view`, and URL `?view=globe` | `filterFromParams` | `view = 'list'` both times | design §7 |
| TC-06 | AC-01 | Vitest | filter `view = 'list'` / `view = 'map'` | `filterToParams` | `list` → no `view` parameter; `map` → `view=map`; `toGameQuery` never contains `view` | design §7 |
| TC-07 | AC-02 | Vitest | filter with `view = 'map'` | `toGameQuery` | same server query as with `view = 'list'` (switching view does not change the request) | design §3 |
| TC-08 | AC-01 | browser | demo venues seeded; host created 3 listed games: two at Demo venue 1, one at Demo venue 3 | open `/games?view=map` | 2 markers; Demo venue 1 marker says 2 games; tapping it shows a panel "Demo venue 1 · District 1 · Demo address, not a real venue" with 2 game cards; a card opens `/g/<code>` | design §5, §7 |
| TC-09 | AC-01 | browser | same data | choose format Singles (no singles games) on the map view | no markers; empty message "No games match these filters." + "Clear filters"; map at city view; Clear keeps `view=map` | design §5 |
| TC-10 | AC-02 | browser | network log on | open list, switch to map, switch back | `/api` requests are only `GET /api/v1/public/games…` and `GET /api/v1/public/venues`; switching view makes no new `/api` request; no request to our server has coordinates | design §3 |
| TC-11 | AC-03 | browser | geolocation mocked to a point 5 km from the visible area | "Use my location" on the map view | map centre and zoom unchanged (equal before / after); no "You are here" dot because outside view; cards show distance; no `/api` URL or body has the mocked coordinates | design §5, D-4 |
| TC-12 | AC-03 | browser | geolocation mocked inside the visible area | "Use my location" | "You are here" dot shown; map centre and zoom unchanged | design §5 |
| TC-13 | AC-04 | browser | network log on | open the map view | tile requests go to `tile.openstreetmap.org` with `Referer` = origin only (`http://localhost:9091/`); requests to our `/api` carry no `Referer`; the page still has `<meta name="referrer" content="no-referrer">`; no tile request outside the visible area plus the library's normal edge tiles (no prefetch code) | OSM, D-3 |
| TC-14 | AC-04 | browser | 320 px wide | open the map view | attribution "© OpenStreetMap contributors" visible bottom-right, not covered, link to openstreetmap.org/copyright | OSM |
| TC-15 | AC-05 | browser | keyboard only | Tab to the switch → Map → Tab to a marker → Enter | panel opens, focus on its heading; Tab reaches the cards and Close; Close returns focus to the marker; visible focus everywhere; targets ≥ 44 px | design §7, §16 |
| TC-16 | AC-05 | browser | tile host blocked (request interception) | open the map view | markers and panel still work; list switch works; no error banner for tiles | design §7 |
| TC-17 | AC-05 | browser | 320 / 768 / 1280 px | open the map view | no horizontal scroll; map below the switch (phone) / right of the filters (768+); page still scrolls with the wheel over an unfocused map | design §7 |
| TC-18 | D-5 | IT (`PlaymatchSchemaIT`) | empty schema | seed twice | exactly 6 venues with ids `demoId("venue:1…6")`, all active, names "Demo venue 1…6", address "Demo address, not a real venue"; second run adds nothing | owner |
| TC-19 | D-5 | IT | demo game already present (old local DB) and no venues | seed | the 6 venues are added; the demo game is unchanged and still unlisted | owner, design §4 |
| TC-20 | all | pipeline | branch complete | `scripts/precommit.sh` and the E2E smoke | both PASS; existing F22 `JsonAllowlist` and access matrix tests unchanged and green | conventions |

## Files

| File | Added / changed | Why |
|---|---|---|
| `frontend/package.json`, `frontend/package-lock.json` | changed | T01 |
| `frontend/src/features/discovery/filters.ts`, `filters.test.ts` | changed | T02 |
| `frontend/src/features/discovery/mapGroups.ts`, `mapGroups.test.ts` | added | T02 |
| `frontend/src/features/discovery/GameMap.tsx` | added | T03 |
| `frontend/src/features/discovery/ViewSwitch.tsx`, `VenueGames.tsx` | added | T04 |
| `frontend/src/features/discovery/FindGamePage.tsx` | changed | T05 |
| `frontend/src/copy/en.ts` | changed | T06 |
| `backend/services/playmatch-service/src/main/java/com/faircourt/playmatch/seed/LocalDemoSeeder.java` | changed | T07 |
| `backend/services/playmatch-service/src/test/java/com/faircourt/playmatch/PlaymatchSchemaIT.java` | changed | T07 |
| `frontend/src/styles/globals.css` | changed | T03: Leaflet zoom buttons 44px (the browser check measured 30px) |
| `.claude/flow/maps/index.md` | changed | T09: map package and `?view=map` |
| planning files of this feature, board, sprint | changed | T09 |

Deleted files: none (deletions need explicit owner consent).

## Commands executed

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-02 | Windows (Git Bash) | `curl https://registry.npmjs.org/<pkg>` for `leaflet`, `@types/leaflet`, `maplibre-gl`, `react-leaflet` (latest version, date, licence, peers) | leaflet 1.9.4 (2023-05-18, BSD-2-Clause); @types/leaflet 1.9.23 (MIT); maplibre-gl 6.20.0 (BSD-3-Clause); react-leaflet 5.0.0 (Hippocratic-2.1, peer react ^19) |
| 2026-12-02 | — | Gate 2 approved by the owner | — |
| 2026-12-02 | WSL | `git fetch origin` (SSH override); `git switch -c feature/game-map` | PASS; branch from `main` `4a7a568` (= `origin/main`) |
| 2026-12-02 | WSL | `docker compose exec -T frontend npm install --save-exact leaflet@1.9.4`; same with `--save-dev @types/leaflet@1.9.23` | PASS; `package.json` + lock updated; `npm ls leaflet` → 1.9.4 in the running container |
| 2026-12-02 | WSL | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` | FAIL: Vitest 85/85 PASS, but `tsc`: "Cannot find module 'leaflet'" (the run image predates the new package). Rerun with `--build` |
| 2026-12-02 | WSL | same with `docker compose run --rm --build --no-deps frontend …` | PASS (Vitest 10 files, 85 tests; build OK; warning: main chunk 520 kB > 500 kB) |
| 2026-12-02 | WSL | same, after lazy-loading `GameMap` | PASS (build: `index` 369.89 kB, `GameMap` chunk 151.99 kB + 15.09 kB CSS; no size warning) |
| 2026-12-02 | WSL | `docker compose run --rm --build backend-format`; `docker compose --profile test run --rm --build backend-test mvn -B -pl services/playmatch-service -am verify` | PASS (playmatch 217 IT, 0 failures, incl. 2 new seeder tests; BUILD SUCCESS) |
| 2026-12-02 | WSL | `docker compose up -d --build playmatch-service`; `docker compose restart frontend`; `psql … from playmatch.venue` | PASS: 6 "Demo venue" rows (plus 2 older "Browser check venue A/B" rows from the Game list browser check, left untouched) |
| 2026-12-02 | Windows | headless Chrome over CDP (`node map-check.mjs`, scratchpad, not committed); the host logs in through the API and creates 3 listed games (2 at Demo venue 1, 1 at Demo venue 3) per run | runs 1–3 stopped in the script, not the app (502 / CSRF while WSL restarted; a cookie bug in the script). Run 4: 19 PASS, 4 FAIL: 3 wrong script oracles (Vite `/src/api/*.ts` modules counted as API calls; distance searched outside the panel; CDP reports `Referer: ""` for `no-referrer`) and 1 real finding: zoom buttons 30 px, fixed in `globals.css`. Final run: **23/23 PASS** (TC-08…TC-17) |
| 2026-12-02 | WSL | `bash scripts/precommit.sh` (stack up) | PASS: `PIPELINE OK` (backend `clean verify` BUILD SUCCESS; Vitest 10 files; frontend build) |
| 2026-12-02 | WSL | `docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify` | PASS: `HostGuestFlowE2E` 12/12, BUILD SUCCESS |

Review-fix reruns (2026-12-02, after `review.md` findings 1, 3, 4):

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-02 | WSL | `docker compose run --rm --build --no-deps frontend …` | FAIL before running: Docker Hub TLS error ("x509: certificate signed by unknown authority", corporate proxy CA) while resolving `node:24.22.2-alpine3.24`. Not a code failure |
| 2026-12-02 | WSL | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"` (image already contains leaflet) | PASS (chain completed; build `index` 370.00 kB, `GameMap` 152.00 kB) |
| 2026-12-02 | Windows | headless Chrome check, `NO_SETUP=1` (no new test games), with new TC-21 (`maxKm=3` + location), TC-17-wheel and a touch observation | **23/23 PASS**, 0 FAIL. TC-21: map view unchanged, markers 2 → 1. Wheel: page `scrollY` 0 → 300, map unchanged. Touch (320 × 640, emulation): one-finger drag pans the map, page `scrollY` stays 0; map height 288 px. Attribution exactly "© OpenStreetMap contributors" |
| 2026-12-02 | WSL | `bash scripts/precommit.sh` (stack up) | PASS: `PIPELINE OK` |
| 2026-12-02 | WSL | E2E smoke `-Pe2e verify` | PASS: 12/12 |
| 2026-12-02 | Windows (Git Bash) | `curl https://unpkg.com/leaflet@1.9.4/src/layer/tile/TileLayer.js \| grep referrerPolicy` | option `referrerPolicy` present (string → `tile.referrerPolicy`) |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01…TC-09 | `PASS` | Vitest `mapGroups.test.ts` 3/3, `filters.test.ts` 15/15 (4 new); browser: 2 markers for 2 venues, "Demo venue 1, 2 games", panel with venue facts and 2 cards linking to `/g/…`; a filter with no result → city view + empty message; Clear keeps `?view=map` |
| AC-02 | TC-07, TC-10, F22 allowlist | `PASS` | Vitest TC-07; browser: only `/api/v1/public/games` and `/api/v1/public/venues`; switching view adds 0 API requests; `PublicGameListIT` 13/13 in the pipeline |
| AC-03 | TC-11, TC-12 | `PASS` | mocked geolocation inside / outside the view: map transform equal before and after; dot inside / not inside the view; 0 API requests with the coordinates; distance shown on the cards |
| AC-04 | TC-13, TC-14 | `PASS` | 24 tile requests, all `strict-origin-when-cross-origin` with `Referer: http://localhost:9091/`; API requests `no-referrer`; meta tag unchanged; attribution "© OpenStreetMap contributors" with the copyright link visible at 320 and 768 px. No prefetch code added. Sub-check "only tiles in view (no prefetch)": `NOT VERIFIED`, relies on Leaflet's default loading, not measured tile by tile. Leaflet prefix removed after review: attribution is exactly "© OpenStreetMap contributors" |
| AC-05 | TC-15…TC-17 | `PASS` | keyboard: marker click / Enter opens the panel with focus on its heading; Close returns focus to the marker; 44 px targets (switch, markers, zoom); no horizontal scroll at 320 / 768 / 1280; tiles blocked → markers, panel and list still work; wheel over an unfocused map scrolls the page (0 → 300 px) without zooming. Touch: one-finger drag pans the map and does not scroll the page; owner chose a shorter phone map (45dvh, 288 px of 640) instead of a plugin (review finding 3). Real-phone touch: `NOT VERIFIED` (emulation only) |

## Deviations from the design

- **Map loads lazily** (`React.lazy` + `Suspense` with the existing "Loading…" copy): internal structure, decided in the build after the first build warned about a 520 kB main chunk. List visitors no longer download Leaflet.
- **"You are here" dot is always drawn at the position**, not only when the position is inside the current view (design §5). Outside the view it is simply not visible until the visitor pans there; the map still never moves to it. TC-11 checks "not inside the view".
- **Leaflet zoom buttons enlarged to 44 px** in `styles/globals.css` (the browser check measured 30 px; §16 needs ≥ 44 px).
- **Attribution:** Leaflet's default "Leaflet |" prefix was shown at first; removed after review (owner 2026-12-02), only "© OpenStreetMap contributors" remains.
- **Map fits the server answer, not the distance-filtered points** (review finding 1, privacy): `GameMap` gets `fitGroups` (all venues of the answer) for the view and `groups` for the markers, so the location never moves the map even with a distance filter.
- **Phone map height 45dvh (min 288 px)** instead of 60dvh (min 320 px) (owner 2026-12-02, review finding 3): one-finger drag pans the map, so more page is left to scroll outside it.
- Owner accepted 2026-12-02: always-drawn "You are here" dot, 44 px zoom buttons in `globals.css`, "Map" as the map region's screen-reader name.

## Notes

- Local database: the browser check created **12 listed test games "Map check …"** (4 runs × 3) as the demo host at Demo venue 1 and 3. Local only; they end about 4 hours after creation and then drop out of the list by themselves. Not deleted (deletion needs the owner's OK).
- WSL stopped between tool calls during the check and took the stack with it; a background `wsl.exe -e sleep` kept it up (see `docs/guides/WSL_LOCAL_DEV.md` section 4).
