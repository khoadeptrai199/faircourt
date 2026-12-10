# S07 — Discovery

| Field | Value |
|---|---|
| Status | `ACTIVE` (reopened 2026-12-10 for F26; back to `DONE` when F26 is `DONE`) |
| Goal | A visitor finds open walk-in games in Ho Chi Minh City without a shared link: a list with filters first, then a map |
| Gate | Not a blueprint §17 gate: Discovery is after the MVP (blueprint §1: "No public discovery … in the first release"; owner 2026-11-17 and 2026-12-01: start after one game works end to end). Gate = each feature's acceptance criteria + the privacy rule that only games the host chose to list appear, with public fields only |
| Blueprint | §1 (out of the first release), §3, §7, §13, §16 (privacy and public DTO rules still apply) |
| Started / finished | 2026-12-01 / 2026-12-02 |

## Features

| ID | Feature | Status |
|---|---|---|
| F22 | [Game list with filters](game-list/README.md) | `DONE` |
| F23 | [Game map](game-map/README.md) | `DONE` |
| F26 | [Game link box](game-link-box/README.md) (placement in S07 decided 2026-12-10) | `IN_REVIEW` |

## Why this order

Owner decision 2026-12-01: list first, map next. The list adds the venue list with coordinates and the host's "Show in Discovery" choice; the map reuses both and only adds the map view (backlog L-14).

## Demo at sprint end

1. Host creates a game at a venue from the list and ticks "Show in Discovery"; a second game stays unlisted.
2. An anonymous visitor opens "Find a game", filters by day, area, format and price; only the listed game appears; "Use my location" sorts by distance.
3. The visitor opens the game and reaches the existing public page and join flow.
4. The host turns "Show in Discovery" off; the game disappears from the list.

## Gate evidence

| Gate item | Result (`PASS` / `FAIL` / `NOT VERIFIED`) | Evidence |
|---|---|---|
| Game list with filters: AC-01…AC-06 | PASS | Game list implement.md, 2026-12-01: `PublicGameListIT`, `CreateGameIT`, `GameListingIT`, access-matrix ITs, Vitest, browser check; `PIPELINE OK`, E2E 12/12. Browser re-check of the "Venue name" label and Create game focus ring after the review fixes: NOT VERIFIED (not re-run) |
| Game map: AC-01…AC-05 | PASS | Game map implement.md / review.md, 2026-12-02: Vitest 85/85, playmatch 217 IT, browser check 23/23, `PIPELINE OK`, E2E 12/12. Sub-checks NOT VERIFIED: tiles limited to the visible area (Leaflet default, not measured), touch on a real phone (emulation only) |
| Only host-listed games appear, public fields only | PASS | `PublicGameListIT` (listed / open / not ended only), `JsonAllowlist` on the list and venue answers (Game list, 2026-12-01); the map uses the same answer and adds no API request (Game map TC-07, TC-10, 2026-12-02) |
| Visitor location stays in the browser | PASS | Game list TC-25 (no coordinates in any request, nothing in storage); Game map TC-11, TC-12, TC-21 (map never moves to the visitor, 0 API requests with the position) |
| Demo at sprint end, steps 1–4 | PASS (each step covered by feature checks, not run as one demo sequence) | Steps 1, 4: Game list TC-12…TC-20, TC-26 (create listed / unlisted game, switch off / on); steps 2, 3: Game list TC-25 (filters, "Use my location", card opens `/g/{code}`) |

## Notes and retro

- 2026-12-01 — Sprint created on the owner's request ("bắt đầu thiết kế Discovery"); split list → map chosen by the owner.
- 2026-12-02 — Both features `DONE` (Game list PR #19, Game map PR #21). Owner closed S07 ("merged, close the discovery sprint"). Still open after the sprint: real venue list (OD-27 a); pre-deployment gate adds a tile provider whose terms allow public use (Game map, OD-31); local test data from browser checks (12 "Map check …" games, 2 "Browser check venue A/B" venues) left in the local database until the owner decides.
