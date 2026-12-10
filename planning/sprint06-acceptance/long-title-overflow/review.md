# F25 review — Long title overflow

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` | 2026-12-09 | `git diff --cached` on `feature/long-title-overflow` (code + planning files) | CHANGES NEEDED (3 low; no code or scope finding) |
| `privacy-reviewer` | 2026-12-09 | same staged diff | NO ISSUES FOUND (2 low notes on the planning docs) |
| Owner | 2026-12-10 | Merged PR #32, confirmed DONE | ACCEPTED |

## Findings

| # | Severity | Where (file:line) | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | low | `implement.md:1` | The first line started with `` `DONE` (2026-12-09) | `` repeated six times before the title, so the heading did not render (caused by my own status edit) | Remove the stray text | `FIXED` |
| 2 | low | `README.md` (feature), end of file | No trailing newline | Add one | `FIXED` |
| 3 | low (note) | `implement.md` "Commands executed" | Neither reviewer could check that the Tailwind classes `min-w-0` and `break-words` exist in Tailwind 4.3.5 (no `node_modules` on the Windows side). `break-words` is used for the first time in the repo. The measured result (title wrapped, 96px high at 320px; 90-letter word stays inside) and `PIPELINE OK` (includes `npm run build`) are the evidence that the classes work | None; the recorded measurement is the evidence | `ACCEPTED (reviewer: no change needed)` |
| 4 | low | `implement.md` (fixed-facts table, TC-04) | Names the local test game id, its public code and the public demo host address `host@faircourt.local` (password only referenced to `.env.example`). Local demo data, not personal data | None needed | `ACCEPTED (reviewer: no change needed)` |
| 5 | note | `implement.md` TC-04 | The join, review and My game pages do not show the game title, and "My game" was checked with `player1` in state `LEFT`. So "no overflow" is expected there and weaker evidence than on the public page and host board. `implement.md` says so | None; stated honestly | `ACCEPTED (recorded)` |

Status: `OPEN` | `FIXED` | `ACCEPTED (owner, reason)`.

Checked without a defect:

- Code diff (`HomePage.tsx`, `HostedGameRow`): exactly two lines, as in design §7 (`<li>` gets `min-w-0`; title `truncate` → `break-words`). No new copy, file, dependency, route, request or identity change; same title shown to the same signed-in host.
- Status: feature README, board row and sprint row all say `IN_REVIEW`; S06 `ACTIVE`; Gate 1 and Gate 2 and D-1…D-3 are in the decision log; L-27 and L-28 are in ROADMAP §6 (D-3).
- Planning docs scan: no password, token, cookie value, IP address, local path or real email address.
- Deviations: none; no deletion; no migration touched.

## Acceptance trace

| AC | Implementation | Test / check | Verdict |
|---|---|---|---|
| AC-01 | `HostedGameRow` classes | TC-07 before: 898>320 and 898>375; TC-01…TC-03 after: no overflow at 320, 375, 768, 1280; title wraps; two columns kept | `PASS` |
| AC-02 | no change needed | TC-04: public page, join, host board, review, My game at 320 and 375: no overflow (title shown on the public page and host board) | `PASS` |
| AC-03 | — | TC-05: 46 page loads, 0 overflow, 0 targets under 44px; TC-06: `PIPELINE OK` | `PASS` |

## Gate

- Pre-commit pipeline: `PASS` (2026-12-09, WSL, `PIPELINE OK` in 2 min 39 s)
- README / `API Document` updated: no (not needed: class names only, no route or behaviour of the API)
- Result: `PASSED` (no open high or medium finding)
- Not verified: game cards on `/games` with this title; page actions and dialogs; landscape; a real phone; the exact Tailwind class list was not inspected (measured result used instead); the PASS numbers come from scratch browser scripts that are not in the repository (design A-1)
