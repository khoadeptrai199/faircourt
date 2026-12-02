# F23 review — Game map

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` | 2026-12-02 | `git diff main` on `feature/game-map` (uncommitted) + new files; design.md, implement.md, CLAUDE.md, ROADMAP OD-30 / OD-31 | Needs owner decision: 2 medium, 4 low, 1 info; nothing badly out of scope |
| `privacy-reviewer` | 2026-12-02 | same diff (frontend, seeder, index.html) | 1 medium, 2 low; no high |
| Owner | 2026-12-02 | decisions on findings 3, 4, 5, 6, 7 | see Findings |

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | medium (privacy) | `GameMap.tsx` fit effect, `FindGamePage.tsx` | With a distance filter in the URL (`maxKm`), "Use my location" removed far venues, the set of points changed and the map re-fitted around the visitor, so tiles of the area around them went to the tile server (breaks design D-4) | The map now fits `fitGroups`: every venue of the server answer, built without the position; the distance filter only hides markers. New browser check TC-21 (`maxKm=3` + location: same centre and zoom, markers 2 → 1) | `FIXED` |
| 2 | low (privacy) | `GameMap.tsx` comment | The comment "the location never moves the map" was wrong for the `maxKm` case | Comment rewritten with the fix | `FIXED` |
| 3 | medium (scope) | `implement.md` AC-05 | AC-05 was `PASS` while the wheel check was not run, and touch was not checked at all | Wheel check added (TC-17-wheel: page scrolls 300 px over an unfocused map, map unchanged). Touch check run: one-finger drag pans the map, the page does not scroll over it (the design's "two-finger pan" assumption was wrong). Owner chose a shorter map on phones (`45dvh`, min 288 px; was `60dvh`) so more of the page scrolls outside it; no new package | `FIXED` / `ACCEPTED (owner 2026-12-02: shorter map on phones; one-finger drag still pans the map)` |
| 4 | medium (scope) | `GameMap.tsx` attribution | Leaflet's default "Leaflet \|" prefix (flag icon, link to leafletjs.com) was user-facing text outside the copy table | Owner: remove. `map.attributionControl.setPrefix(false)`; browser check: attribution text is exactly "© OpenStreetMap contributors" at 320 and 768 px | `FIXED` |
| 5 | low (scope) | `GameMap.tsx` "You are here" | Dot always drawn at the position, not only when inside the view (design §5) | Owner accepts; the map still never moves to it | `ACCEPTED (owner 2026-12-02)` |
| 6 | low (scope) | `styles/globals.css` | New global rule enlarging Leaflet zoom buttons to 44 px (scoped to `.leaflet-container`) | Owner accepts (§16 target size) | `ACCEPTED (owner 2026-12-02)` |
| 7 | low (scope) | `GameMap.tsx` region `aria-label` | Approved word "Map" reused as the map region's screen-reader name | Owner accepts | `ACCEPTED (owner 2026-12-02)` |
| 8 | low (scope) | `implement.md` AC-04 | "Only tiles in view" was claimed with AC-04 `PASS` but not measured tile by tile | AC-04 evidence now marks that sub-check `NOT VERIFIED` | `FIXED` |
| 9 | low (privacy, info) | `design.md` §8 | Third-party tile flow checklist item unticked | Owner approved OD-31 (a) at Gate 1; pre-deployment gate line in `CLAUDE.md` (2026-12-02). Item ticked | `FIXED` |
| 10 | info (scope) | local database | 12 listed test games "Map check …" and 2 "Browser check venue A/B" venues from browser checks | Reported; not deleted (needs the owner's OK) | `OPEN (owner decides)` |

## Acceptance trace

| AC | Implementation | Test / check | Verdict |
|---|---|---|---|
| AC-01 | `GameMap.tsx`, `mapGroups.ts`, `VenueGames.tsx`, `ViewSwitch.tsx`, `FindGamePage.tsx`, `filters.ts` (`view`) | Vitest `mapGroups.test.ts` 3, `filters.test.ts` +4; browser TC-08, TC-09 | `PASS` |
| AC-02 | map uses the existing `listGames` answer only | Vitest TC-07; browser TC-10; `PublicGameListIT` in the pipeline | `PASS` |
| AC-03 | position only in page state; fit from `fitGroups`; dot without pan | browser TC-11, TC-12, TC-21 | `PASS` |
| AC-04 | tile layer `referrerPolicy`, OSM attribution only, no prefetch code | browser TC-13, TC-14 | `PASS` (tiles-in-view sub-check `NOT VERIFIED`) |
| AC-05 | 44 px targets, focus handling, `scrollWheelZoom` off until focus, 45dvh phone map | browser TC-15, TC-16, TC-17 (+ wheel); touch observed | `PASS` (touch: owner-accepted behaviour, finding 3) |

## Gate

- Pre-commit pipeline: `PASS` (2026-12-02, WSL, after all fixes: `PIPELINE OK`); E2E smoke 12/12
- README / `API Document` updated: no (no API change; `README.md` stays empty by owner request)
- Result: `PASSED` — waiting for the owner (Gate 3)
- Not verified: tile requests limited to the visible area (Leaflet default, not measured); touch behaviour on a real phone (only headless Chrome touch emulation); demo coordinates against a real map
