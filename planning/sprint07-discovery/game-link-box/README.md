# F26 — Game link box

| Field | Value |
|---|---|
| Sprint | S07 Discovery |
| Status | `DONE` |
| Blueprint | §3 (public game page for anyone with the link), §13 (public code), §16 (route `/g/:publicCode`, 44px targets), §17 (320px) |
| Depends on | F02 (Public game page), F20 (Look and feel) |
| Waiting for | — |
| Suggested branch | `feature/game-link-box` |
| Last updated | 2026-12-10 |

Docs: [design.md](design.md) · [implement.md](implement.md) · [review.md](review.md)

## Goal

A visitor who got a game link (or only the short code) from the host pastes it into the "Got a game link?" panel on the home page and lands on that game's public page, without leaving the app to find the link in a chat.

## Scope

- In: the "Got a game link?" panel on `/` becomes usable (tap → text box → "Open"); a small pure helper that takes the game code out of the pasted text; new copy (needs approval).
- Out: any backend or API change; reading the clipboard automatically; QR scan; joining directly from the box (the public page and its Join button stay as they are); the "Find a game" list (F22) and map (F23); the sign-in-required rule for Find a game (L-30).

## Acceptance criteria (draft until the design is APPROVED)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Pasting a full game link, a path (`/g/CODE`) or only the code, then "Open" (or Enter), goes to `/g/CODE` | Vitest (helper) + browser check |
| AC-02 | Text that is not a link to this site's game page (another site, `javascript:`, empty, several words with no link) shows an error, stays on `/`, and sends no request | Vitest + browser check |
| AC-03 | Works on a phone and with the keyboard only: box is a real labelled field, targets ≥ 44px, no horizontal scroll at 320px, focus moves into the box when it opens, error is announced | browser check |
| AC-04 | Nothing else changes: the rest of the home page and every other page behave as before; the pre-commit pipeline is green | browser re-check + `bash scripts/precommit.sh` |

## Design notes

Frontend only. One new pure helper (`lib/gameLink.ts`) tested with Vitest, and the panel in `HomePage.tsx` turns into a small open/close section. The helper only ever returns a code; the app then navigates to its own route, so no pasted text can send the visitor to another site. Details in [design.md](design.md).

## Open decisions

| ID | Question | Status |
|---|---|---|
| D-1 | What does the helper accept: only the link / code alone, or also a chat message that contains a link | DECIDED (b) also a message with a link, 2026-12-10 |
| D-2 | A pasted `/g/CODE/join` link: go to the public page or straight to the join page | DECIDED (a) public page, 2026-12-10 |
| D-3 | New copy strings (design §7) | DECIDED approved as written, 2026-12-10 |
| D-4 | Placement: reopen S07 Discovery (as F25 reopened S06) or start a new sprint | DECIDED (a) S07, 2026-12-10 |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-10 | Item L-29 (ROADMAP §4.1 step 1, approved order) started as feature F26; design drafted ([design.md](design.md)); waiting for Gate 1 | owner: "làm design cho ô dán game link" |
| 2026-12-10 | Gate 1 (spec) approved by the owner ("duyệt thiết kế, viết kế hoạch"): design.md with D-1 (b), D-2 (a), D-3 (copy as written), D-4 (a) S07; the owner gave no other answers, so the recommendations were taken. Status APPROVED | conversation 2026-12-10 |
| 2026-12-10 | Plan written ([implement.md](implement.md)): T01–T09, TC-01…TC-14; waiting for Gate 2 | /feature |
| 2026-12-10 | Gate 2 (plan) approved by the owner ("duyệt kế hoạch, làm đi"): tasks T01–T09 and test cases TC-01…TC-14. Status IN_PROGRESS | conversation 2026-12-10 |
| 2026-12-10 | Built T01–T09: helper + tests, `GameLinkBox`, copy; browser check 48/48, Vitest 92/92, `PIPELINE OK`. Layout bug at 1280px found by screenshot and fixed. Review: scope-guardian 3 low, privacy-reviewer 4 low (+1 note); 4 fixed, rest accepted or pending owner (trailing punctuation, length cap). Status IN_REVIEW, waiting for Gate 3 | [implement.md](implement.md), [review.md](review.md) |
| 2026-12-10 | Owner change (UI only): the field is visible from the start, no tap-to-open. Rebuilt; browser script 46/46, Vitest 92/92, `PIPELINE OK`. Owner asked to commit and push when it passes (no Claude co-author line). Status stays IN_REVIEW until the owner opens the PR and confirms DONE | conversation 2026-12-10 |
| 2026-12-10 | Gate 3 (result): the owner merged PR #34 (merge commit `0e2e13e` on `main`) and asked to mark the feature done. Status DONE; S07 closed again | conversation 2026-12-10 |
