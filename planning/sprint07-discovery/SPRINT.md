# S07 — Discovery

| Field | Value |
|---|---|
| Status | `ACTIVE` |
| Goal | A visitor finds open walk-in games in Ho Chi Minh City without a shared link: a list with filters first, then a map |
| Gate | Not a blueprint §17 gate: Discovery is after the MVP (blueprint §1: "No public discovery … in the first release"; owner 2026-11-17 and 2026-12-01: start after one game works end to end). Gate = each feature's acceptance criteria + the privacy rule that only games the host chose to list appear, with public fields only |
| Blueprint | §1 (out of the first release), §3, §7, §13, §16 (privacy and public DTO rules still apply) |
| Started / finished | 2026-12-01 / — |

## Features

| ID | Feature | Status |
|---|---|---|
| F22 | [Game list with filters](game-list/README.md) | `WAITING_APPROVAL` |
| F23 | [Game map](game-map/README.md) | `BACKLOG` |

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

## Notes and retro

- 2026-12-01 — Sprint created on the owner's request ("bắt đầu thiết kế Discovery"); split list → map chosen by the owner.
