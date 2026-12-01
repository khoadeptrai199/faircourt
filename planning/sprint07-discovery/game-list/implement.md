# F22 implementation — Game list with filters

Design: [design.md](design.md) (`WAITING_APPROVAL`)

Branch: `feature/game-list`, from `main` (`3d57f03`).

## Tasks (draft; full plan and test cases at Gate 2)

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-04 | playmatch `V3__venue_and_listing.sql` (venue table, `game.venue_id`, `game.listed`, check, index); venue rows per OD-27 | `TODO` |
| T02 | AC-01…AC-03 | `DiscoveryFilter`, `ListedGameQuery`, `PublicGameListController`, `VenueQuery`, `PublicVenueController` + ITs, allowlist | `TODO` |
| T03 | AC-04 | Create game: `venueId`, `listed` (+ ITs) | `TODO` |
| T04 | AC-05 | listing switch route, `GameListingService`, host board fields (+ access matrix ITs, 409 row check) | `TODO` |
| T05 | AC-01, AC-05 | gateway route table: three routes + `GatewayAccessMatrixIT` rows | `TODO` |
| T06 | AC-06 | frontend: `api/discovery.ts`, types, `lib/distance.ts`, `features/discovery/*` (page, filters, card), `/games` route, home link, copy | `TODO` |
| T07 | AC-04, AC-05 | frontend: Create game venue picker + checkbox; host board switch | `TODO` |
| T08 | all | `scripts/precommit.sh`, E2E smoke still green, browser check (TC-11), fresh-session reviews, docs | `TODO` |

## Commands executed

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-01 | Windows | `git switch -c feature/game-list` (from `main` `3d57f03`) | PASS |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 … AC-06 | — | `NOT VERIFIED` | not built yet |
