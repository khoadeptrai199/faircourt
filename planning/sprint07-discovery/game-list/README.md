# F22 — Game list with filters

| Field | Value |
|---|---|
| Sprint | S07 Discovery |
| Status | `DONE` |
| Blueprint | §1 (out of the first release; post-MVP by owner direction), §3, §13, §16 |
| Depends on | F08 (Create game), F06 (Host board), F03 (Public game page) |
| Waiting for | — (real venue list, OD-27 (a), still to come from the owner) |
| Suggested branch | `feature/game-list` |
| Last updated | 2026-12-01 |

Docs: [design.md](design.md) · [implement.md](implement.md) · [review.md](review.md)

## Goal

A visitor opens "Find a game" and sees the open walk-in games in Ho Chi Minh City that their hosts chose to list, filters them by day, start time, area, format, price and distance, and opens one to join.

## Scope

- In: venue list (name, address, area, coordinates) in playmatch; "Show in Discovery" on Create game (default off) and a host switch on the board; public list + venue routes; `/games` page with filters; distance computed in the browser.
- Out: map (F23); level filter (no game level yet); host name / slots left (L-23); home "near you" (L-21); hosts adding venues.

## Acceptance criteria (draft until the design is APPROVED)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | The list shows only listed, open, not-ended games, soonest first, and every filter narrows it as designed | IT |
| AC-02 | List and venue answers contain only the allowlisted public fields | `JsonAllowlist` |
| AC-03 | Bad filter values answer 400 | IT |
| AC-04 | Create game stores the chosen venue; "Show in Discovery" is off by default and needs a venue from the list | IT |
| AC-05 | Only the game's host can turn listing on / off, only while open | `AccessMatrixIT`, `GatewayAccessMatrixIT`, IT (409 with row unchanged) |
| AC-06 | The page works from 320 px, by keyboard, with and without location; the visitor's location is never sent to the server | Vitest + browser check |

## Open decisions

| ID | Question | Status |
|---|---|---|
| OD-27 | Source of the real venue rows (no invented venues) | DECIDED 2026-12-01: owner sends the real list; clearly fake demo rows at owner-picked points meanwhile |
| OD-28 | Area labels: old district names or new wards | DECIDED 2026-12-01: familiar old district names |
| OD-29 | Host can turn listing off / on after creation | DECIDED 2026-12-01: yes, switch on the host board while open |

## Decision log

- 2026-12-01 — Owner asked to start the Discovery design. Owner choices: list first, map next (new sprint S07); host opts in per game, default off; fixed venue list; filters date / time, area, price + format, distance.
- 2026-12-01 — Design drafted ([design.md](design.md)); waiting for Gate 1.
- 2026-12-01 — Gate 1 (spec) approved by the owner: all recommendations (OD-27 a+b, OD-28 a, OD-29 a; D-4 … D-8 and the copy table as written). Status `APPROVED`.
- 2026-12-01 — Gate 2 (plan) approved by the owner ("duyệt hết như đề xuất"): T01–T08, TC-01…TC-27. No demo venue points given yet, so the seeder adds no demo venues (T01). Status `IN_PROGRESS`.
- 2026-12-01 — Built (T01–T08): pipeline PASS, E2E 12/12, browser check PASS; three fresh-session reviews, fixes applied ([review.md](review.md)). Status `IN_REVIEW`.
- 2026-12-01 — Owner review decisions: card keeps "6+ sets per player"; "Starts after" without a day = Today and the "Shown in Discovery: On / Off" label accepted; new copy "Venue name" for the free-text field when "Other venue" is picked; games at an inactive venue are hidden and listing cannot be turned on there; Create game date / time inputs get the same `:focus` outline fix.
- 2026-12-01 — Owner decisions applied (Venue name label, inactive venue hidden, Create game focus fix); pipeline PASS, E2E 12/12. Waiting for Gate 3.
- 2026-12-01 — Gate 3: owner merged PR #19 and confirmed `DONE` ("đã merge PR, xác nhận DONE"). Status `DONE`.
