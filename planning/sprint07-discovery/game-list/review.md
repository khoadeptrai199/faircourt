# F22 review — Game list with filters

## Reviewers

| Reviewer | Date | Scope | Verdict |
|---|---|---|---|
| `flow-reviewer` (fresh session) | 2026-12-01 | working tree vs `feature/game-list` HEAD (backend + frontend) | MINOR_REWORK, 76/100; all override gates PASS |
| `scope-guardian` | 2026-12-01 | same | needs owner decision on small UI points; no unapproved route, dependency, copy key, invented venue, deletion or edited migration |
| `privacy-reviewer` | 2026-12-01 | same | no high / medium issues; 2 low test gaps |
| Owner | — | Gate 3 | pending |

One review round; fixes were checked by the frontend checks, backend verify, the pipeline, the E2E smoke and the browser check, not by a second review.

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | medium | TC-25 / TC-26 / TC-27 | Browser checks and pipeline + E2E not run at review time | Run 2026-12-01 (implement.md "T08 validation") | `FIXED` |
| 2 | low | `discovery/filters.ts` | A shared link with a past date answers 400 forever | Dates outside today … today + 13 dropped when the URL is read | `FIXED` |
| 3 | low | `FindGamePage` | `area` from the URL narrowed the list while the area controls were hidden | Only areas offered by the loaded venue list are sent | `FIXED` |
| 4 | low | `FindGamePage` | Unchecked `JSON.parse(...) as GameQuery` | Query memoised from the filter | `FIXED` |
| 5 | low | `gameForm.test.ts` | No test that "Show in Discovery" starts off | Added | `FIXED` |
| 6 | low | `GatewaySecurityConfig` | Comment above the body-limit filter outdated | Updated | `FIXED` |
| 7 | low | `GameListingIT` | No valid guest identity token case at the service | Not possible: `IdentityToken` issues account tokens only; the guest-cookie 401 is covered in `GatewayAccessMatrixIT` | `ACCEPTED` |
| 8 | low | `implement.md` | Deviations not recorded (SQL test data, venue name check, index, duplicated price rule), broken table | Recorded, table fixed | `FIXED` |
| 9 | low | `FilterPanel` date input | Browser check: focus style read as missing on the date input | Screenshots show focus is visible; `:focus` classes added anyway | `FIXED` |
| 10 | medium (copy) | `GameCard` | Card says "6+ sets per player" (existing string); design prose said "At least N sets per player" without a copy key | Owner 2026-12-01: keep "6+ sets per player" | `ACCEPTED` |
| 11 | low | `FilterPanel` | "Starts after" with no day sets the day to Today; pressing the active day chip clears day and time | Owner 2026-12-01: accepted as built | `ACCEPTED` |
| 12 | low | `GameStrip` | Label "Shown in Discovery: On / Off" joins approved words with ":" | Owner 2026-12-01: accepted as built | `ACCEPTED` |
| 13 | low | `CreateGamePage` | With "Other venue" two fields are labelled "Venue" (both approved strings) | Owner 2026-12-01: new copy "Venue name" for the free-text field when "Other venue" is picked; done | `FIXED` |
| 14 | low | `ListedGameQuery` | A listed game stays in the list when its venue is later made inactive | Owner 2026-12-01: hide them; list requires an active venue, listing on at an inactive venue → 400; ITs added | `FIXED` |
| 15 | low | `ListedGameQuery` | Price-range rule duplicated from `PublicGameQuery` | Recorded; possible later refactor | `ACCEPTED` |
| 16 | info | Create game (older code) | The same `:focus-visible`-only pattern exists on the Create game date / time inputs | Owner 2026-12-01: fixed here (`:focus` classes on the Create game date and time inputs) | `FIXED` |

## Gate

- Pre-commit pipeline: `PASS` (2026-12-01, WSL, final tree)
- E2E smoke: `PASS` 12/12
- Browser check: `PASS` (TC-25, TC-26)
- Result: `PASSED`; all owner points decided 2026-12-01. Browser check of the "Venue name" label and the Create game focus ring after the last change: not run
