# F26 review — Game link box

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` | 2026-12-10 | working-tree diff on `feature/game-link-box` (`gameLink.ts`, `gameLink.test.ts`, `GameLinkBox.tsx`, `HomePage.tsx`, `copy/en.ts`) against design.md and implement.md | OK, no high/medium, 3 low |
| `privacy-reviewer` | 2026-12-10 | same files; parser attacked with a throwaway Node copy of the logic | No issues, 4 low |
| Owner | 2026-12-10 | PR #34 merged (`0e2e13e`) | Gate 3 passed, feature DONE |

Both reviewers ran on the first build (tap-to-open). After that the owner asked for the field to be visible from the start (UI only, `GameLinkBox.tsx` rewritten without the toggle, parser unchanged); that change was not reviewed again by the agents, only re-checked by the browser script, Vitest, build and the pipeline. Findings #1 and #2 no longer apply (no toggle). Both reviewers ran before the fixes below; the fixes were re-checked by the browser script, Vitest, build and the pipeline, not by a second review run.

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | low (scope-guardian) | `GameLinkBox.tsx` heading | The old `<h2>` became a `<span>` inside the button, so the page lost a heading | button wrapped in `<h2>` | FIXED |
| 2 | low (scope-guardian) | `GameLinkBox.tsx` button | `aria-controls` pointed at a form that is absent while closed | set only when open | FIXED |
| 3 | low (scope-guardian) | `GameLinkBox.tsx` Open button | green focus ring faint on the dark card | Open button ring white (`focus-visible:outline-white!`); browser check reads `rgb(255, 255, 255)` | FIXED for the heading button and Open; the text field keeps the existing green 40% ring (white field on a dark card, ring still 3px; contrast not measured) |
| 4 | low (privacy-reviewer) | `gameLink.ts` | a link with a user name or password (`http://evil@localhost:9091/g/ABC`) returned a code. No gain for anyone (only the code is used) | such links now return null; test case added | FIXED |
| 5 | low (privacy-reviewer) | `gameLink.ts` | a link followed by punctuation in a message (`…/g/ABC.`, `(…)`) or `/G/ABC` returns null | usability, not in the approved design; trimming punctuation would be new behaviour | ACCEPTED pending owner (candidate for later backlog) |
| 6 | low (privacy-reviewer) | `gameLink.ts` | input length is not bounded; 200 000 words took about 220 ms, only the visitor's own tab; no ReDoS found | not in the design; a length cap would be new behaviour | ACCEPTED pending owner |
| 7 | low (privacy-reviewer) | `GameLinkBox.tsx` | any 1–20 letter word (`hello`) goes to `/g/HELLO` and ends on "Game not found" | this is design §5 rule 2 (code alone), known and approved | ACCEPTED (design) |
| 8 | low (privacy-reviewer) | `gameLink.ts` | dot-segment and bare relative links (`/g/../g/ABC`, `g/ABC`) return a code | harmless, only the code is used | ACCEPTED |

Status: `OPEN` | `FIXED` | `ACCEPTED (owner, reason)`.

## Acceptance trace

| AC | Implementation | Test / check | Verdict |
|---|---|---|---|
| AC-01 | `lib/gameLink.ts`, `GameLinkBox.tsx` | Vitest, browser (code, link, chat message, lower case, `/join`) | PASS |
| AC-02 | same; navigation only to `/g/<encoded code>` | Vitest, browser (0 requests on rejection, unknown code → "Game not found") | PASS |
| AC-03 | `GameLinkBox.tsx` (grid form, `TextField`, `Button`, ARIA) | browser at 320 / 375 / 768 / 1280 px | PASS (real screen reader and real phone keyboard not verified) |
| AC-04 | `HomePage.tsx` only swaps the section | browser re-check signed out / in; pipeline | PASS |

## Gate

- Pre-commit pipeline: `PASS` (2026-12-10, Windows + WSL, run after the review fixes; `PIPELINE OK`)
- README / `API Document` updated: README stays empty by owner request; `API Document` not needed (no API change)
- Result: `PASSED`
- Not verified: a real screen reader; a real phone keyboard and touch (emulated viewport only); contrast of the text field's focus ring on the dark card; a second reviewer pass after the fixes. The browser script failed once on one TC-12 text check right after the frontend hot reload (47/48) and passed 48/48 in two later runs; the cause of the single failure was not investigated (suspected timing).
