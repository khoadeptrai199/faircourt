# F23 — Game map

| Field | Value |
|---|---|
| Sprint | S07 Discovery |
| Status | `DONE` |
| Blueprint | §1 (out of the first release), §3, §13 |
| Depends on | F22 |
| Waiting for | — |
| Suggested branch | `feature/game-map` |
| Last updated | 2026-12-02 |

Docs: [design.md](design.md) · [implement.md](implement.md) · [review.md](review.md)

## Goal

A visitor sees the listed games of Ho Chi Minh City as points on a map and taps one to see its summary and open it (backlog L-14, L-22).

## Scope

- In: map view of the same public list as F22 (venue coordinates from F22); tap a point → summary card → public game page.
- Out: real-time court / people updates (needs Kafka / WebSocket, later), call or chat with the host (L-15, L-16), join request flow (L-24), animations (L-25).

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Listed games appear as points at their venue (one point per venue), with the same filters as the list; tapping a point shows that venue's game cards, and a card opens the public game page | Vitest + browser |
| AC-02 | The map uses only the public list answer (no new route, no names, no players) | allowlist + network check |
| AC-03 | The visitor's location is never sent to our server and the map does not move to it by itself | browser (mocked geolocation) |
| AC-04 | Tile server terms are met (attribution visible; Referer only on tile requests, origin only; no prefetch) | browser |
| AC-05 | Works from 320 px, by keyboard, and when tiles fail to load; the list stays available | browser |

## Open decisions

| ID | Question | Status |
|---|---|---|
| OD-30 | Map library (new npm package) | DECIDED 2026-12-02: Leaflet 1.9.4 only (+ @types/leaflet 1.9.23 dev) |
| OD-31 | Tile provider (outside server sees IP and viewed area) | DECIDED 2026-12-02: OpenStreetMap standard tiles for local / pilot; move before a public launch |

## Decision log

- 2026-12-01 — Created as backlog in S07 (owner: list first, map next).
- 2026-12-02 — Design drafted ([design.md](design.md)): List / Map switch on `/games`, no backend change; waiting for Gate 1.
- 2026-12-02 — Gate 1 (spec) approved by the owner: Leaflet only (OD-30 a), OpenStreetMap tiles (OD-31 a), tile Referer origin-only (D-3 a), map does not jump to the visitor (D-4 a), List / Map switch on `/games`, copy table as written. Venues (D-5): owner asked Claude to create the values in Ho Chi Minh City → clearly fake demo venues at approximate points, local demo seeder only. Status `APPROVED`.
- 2026-12-02 — Plan written ([implement.md](implement.md)): T01–T09, TC-01…TC-20, 6 demo venues; waiting for Gate 2.
- 2026-12-02 — Gate 2 (plan) approved by the owner: T01–T09, TC-01…TC-20, 6 demo venues; seeder adds venues only, no listed demo games (G-1). Status `IN_PROGRESS`.
- 2026-12-02 — Built T01–T09 on `feature/game-map`: Vitest 85/85, playmatch 217 IT, browser check 23/23, `PIPELINE OK`, E2E 12/12 ([implement.md](implement.md)). Status `IN_REVIEW`.
- 2026-12-02 — Review ([review.md](review.md)): scope-guardian + privacy-reviewer. Fixed: map re-fit around the visitor with a distance filter (privacy, medium), AC evidence gaps. Owner decisions: shorter map on phones (one-finger drag pans the map), Leaflet credit removed, always-drawn location dot / 44 px zoom buttons / "Map" region name accepted. Reruns: browser 23/23, `PIPELINE OK`, E2E 12/12. Result `PASSED`; waiting for Gate 3.
- 2026-12-02 — Gate 3: owner merged PR #21 and confirmed `DONE` ("merged now, mark game map done"). Status `DONE`.
