# F26 implementation — Game link box

Design: [design.md](design.md) (`APPROVED` 2026-12-10). Plan below waits for Gate 2.

## Tasks

Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`. Frontend only; no backend task.

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-01 | Before relying on upper-casing: call `GET /api/v1/public/games/{code}` with the demo game's code in upper and in lower case through the gateway; record both answers (TC-14) | `DONE` |
| T02 | AC-01, AC-02 | Write the Vitest cases TC-01…TC-06 in `frontend/src/lib/gameLink.test.ts` first and run them: they must fail (helper missing) | `DONE` |
| T03 | AC-01, AC-02 | Add `frontend/src/lib/gameLink.ts`: `parseGameLink(input, origin): string \| null` per design §5; no React, no `window` access (origin is a parameter). Run the tests until TC-01…TC-06 pass | `DONE` |
| T04 | AC-01 | Add the six keys to `frontend/src/copy/en.ts` under `home` (`linkTitle`, `linkBody` moved unchanged; `linkLabel`, `linkOpen`, `linkEmpty`, `linkInvalid` new, wording as in design §7) | `DONE` |
| T05 | AC-01, AC-02, AC-03 | Add `frontend/src/features/home/GameLinkBox.tsx` (heading `<button>` with `aria-expanded`/`aria-controls`, form with `TextField` + `Button`, focus into the field on open, `role="alert"` error, `aria-invalid`, `aria-describedby`, navigate to `/g/<encoded code>` only); replace the link `<section>` in `HomePage.tsx` with it (same classes when closed) | `DONE` |
| T06 | AC-03 | Responsive: stacked form under 768px, one row from 768px, field and "Open" ≥ 44px, no overflow with a 300-character paste | `DONE` |
| T07 | AC-01…AC-03 | Browser check in real Chrome (scratch script outside the repo, assumption A-1): TC-07…TC-11 at 320, 375, 768, 1280 px; record request log for TC-08 | `DONE` |
| T08 | AC-04 | Re-check the signed-out and signed-in home page (TC-12); run `npm run test`, `format:check`, `build` in the frontend container, then `bash scripts/precommit.sh` with the stack up (TC-13) | `DONE` |
| T09 | AC-04 | Fill Acceptance evidence below; set status `IN_REVIEW` on the three places | `DONE` |

Order: T01 → T02 → T03 → T04 → T05 → T06 → T07 → T08 → T09. T01 may change the helper only by removing the upper-casing line (if lookup is case-insensitive it is harmless and stays).

## Test cases

Oracle: design §5 rules (approved by the owner at Gate 1) unless stated. Origin in unit cases = `http://localhost:9091`.

| TC | Covers | Layer | Given | When | Then (status, body, rows, message) | Oracle |
|---|---|---|---|---|---|---|
| TC-01 | AC-01 | Vitest | input `http://localhost:9091/g/ABCD2345` | `parseGameLink` | `'ABCD2345'` | design §5 rule 3 |
| TC-02 | AC-01 | Vitest | inputs `/g/ABCD2345`, `/g/ABCD2345/`, `/g/ABCD2345/join`, `/g/ABCD2345?x=1#y` | `parseGameLink` | each returns `'ABCD2345'` (D-2: `/join` gives the public code) | design §5 rule 3, D-2 |
| TC-03 | AC-01 | Vitest | inputs `ABCD2345`, `  abcd2345 \n` | `parseGameLink` | each returns `'ABCD2345'` | design §5 rule 2 |
| TC-04 | AC-01 | Vitest | `Join us tonight: http://localhost:9091/g/ABCD2345 see you!` (also with a line break before the link) | `parseGameLink` | `'ABCD2345'`; with two links, the first valid one wins | design §5 rule 3, D-1 |
| TC-05 | AC-02 | Vitest | `https://evil.example/g/ABCD2345`, `//evil.example/g/ABCD2345`, `http://localhost:9091@evil.example/g/ABCD2345`, `javascript:alert(1)`, `data:text/html,x`, `http://localhost:9092/g/ABCD2345` | `parseGameLink` | `null` for each | design §5 rule 3 (OWASP unvalidated redirects) |
| TC-06 | AC-02 | Vitest | `''`, `'   '`, `'hello there'`, `/login`, `/g/`, `/host/games/123`, a 21-character word, `ab-cd` | `parseGameLink` | `null` for each | design §5 rules 1, 2, 4 |
| TC-07 | AC-01 | browser | home page signed out; the demo game's code read from `docker compose logs playmatch-service` | tap "Got a game link?", type the code, tap "Open" | URL is `/g/<code>`, public page shows the game | design §7 |
| TC-08 | AC-02 | browser | box open | submit `https://evil.example/g/X` | `role="alert"` shows the invalid text, URL stays `/`, network log has 0 new requests, field keeps its text | design §7, §8 |
| TC-09 | AC-02 | browser | box open | submit `ZZZZZZZZ` | goes to `/g/ZZZZZZZZ`, existing "Game not found" state shows | design §5 rule 2 |
| TC-10 | AC-03 | browser | box open, 300-character text pasted | at 320, 375, 768, 1280 px | `scrollWidth` equals the viewport width; field and "Open" are ≥ 44px high | blueprint §17, F25 method |
| TC-11 | AC-03 | browser | keyboard only | Tab to heading, Enter, type, Enter | focus is in the field after open; submit works; empty submit shows the empty text in `role="alert"`; `aria-expanded` toggles; focus ring visible on heading, field, button; closing clears text and error | blueprint §16 |
| TC-12 | AC-04 | browser | signed-out and signed-in home page | open `/` at 375 and 1280 px | "Find a game", "Games you host", "How it works" unchanged; the closed link card looks as before; no overflow, no button under 44px | design §1 |
| TC-13 | AC-04 | pipeline | stack up | `bash scripts/precommit.sh` | `PIPELINE OK` | CLAUDE.md 2026-11-16 |
| TC-14 | AC-01 | HTTP | stack up | `GET` the public game by code in upper and lower case | both answers recorded (200 / 404); decides whether upper-casing matters | running service |

Also: TC-02 and TC-03 each include one case whose result must change if the helper is broken on purpose (T02 runs the tests before the helper exists and they must fail, so the tests prove they can see a fault).

## Files

| File | Added / changed | Why |
|---|---|---|
| `frontend/src/lib/gameLink.ts` | added | pure helper |
| `frontend/src/lib/gameLink.test.ts` | added | TC-01…TC-06 |
| `frontend/src/features/home/GameLinkBox.tsx` | added | the box |
| `frontend/src/features/home/HomePage.tsx` | changed | link section replaced by `GameLinkBox` |
| `frontend/src/copy/en.ts` | changed | six `home.link*` keys |
| `planning/…` (this folder, board, sprint, roadmap) | changed | status and evidence |

Deleted files: none (deletions need explicit owner consent).
Not touched: backend, `compose.yaml`, `package.json`, `API Document/` (no API change), `README.md`.

## Commands executed

Only commands that were actually run, with their real result.

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-10 | Windows + WSL | `curl http://localhost:9090/api/v1/public/games/{7RQGQ484, 7rqgq484, ZZZZZZZZ}` (T01, TC-14) | 200, 200, 404: the lookup also finds a lower-case code, so upper-casing in the helper is harmless and stays |
| 2026-12-10 | WSL | `docker compose exec -T frontend npx vitest run src/lib/gameLink.test.ts` before the helper existed (T02) | FAIL as expected: module `./gameLink` not found, 0 tests |
| 2026-12-10 | WSL | same command after adding `lib/gameLink.ts` (T03) | PASS, 7 tests |
| 2026-12-10 | WSL | `docker compose exec -T frontend npx prettier --write …`, `npm run build`, `npm run test` | build OK; Vitest 11 files, 92 tests PASS |
| 2026-12-10 | Windows (Chrome headless, CDP) | scratch script `linkbox-check.mjs` (outside the repo, A-1), first run | 44/44 PASS |
| 2026-12-10 | Windows | screenshots at 375 and 1280 px of the open box with an error | 1280 px showed the field squeezed to about 30 px (layout bug the first script did not catch); fixed with a grid (`md:grid-cols-[1fr_auto]`) and a width assertion added to the script |
| 2026-12-10 | Windows | same script after the fix | 48/48 PASS; screenshot at 1280 px checked by eye |
| 2026-12-10 | WSL | `bash scripts/precommit.sh` (run twice; the second run after the layout fix) | `PIPELINE OK` (exit 0) |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-01…TC-04, TC-07, TC-14 | `PASS` | Vitest `gameLink.test.ts` (full link, path, `/join`, query, code alone, lower case, chat message); browser: real code → `/g/7RQGQ484` and the public page shows the demo game; full link, chat message, lower case and `/join` link all land on `/g/7RQGQ484`; lookup answers 200 for the lower-case code |
| AC-02 | TC-05, TC-06, TC-08, TC-09 | `PASS` | Vitest: other origin, `//host`, userinfo trick, `javascript:`, `data:`, other port, empty, sentence, `/login`, `/g/`, `/host/games/123`, 21 characters, `ab-cd` → null; browser: `https://evil.example/g/X` shows the invalid text, stays on `/`, field keeps its text, **0 requests** sent; empty submit shows the empty text; `ZZZZZZZZ` goes to `/g/ZZZZZZZZ` and shows "Game not found" |
| AC-03 | TC-10, TC-11 | `PASS` | browser at 320, 375, 768, 1280 px: no horizontal scroll with a 300-character paste, field 48 px and Open 44 px high, field ≥ 60% of the form, no target under 44 px, focus moves into the field on open, `aria-expanded` toggles, `role="alert"`, `aria-invalid`, `aria-describedby`, 3 px focus outline on heading, field and Open; closing clears text and error. NOT VERIFIED: a real screen reader, a real phone keyboard (emulated viewport only); the focus ring on the dark card is the existing green at 40% opacity and is visible but faint (not measured for contrast) |
| AC-04 | TC-12, TC-13 | `PASS` | browser: signed-out and signed-in home pages at 375 and 1280 px keep "Find a game", "Games you host", "How it works" and the link card, no overflow, no target under 44 px; `PIPELINE OK`; Vitest 92/92 |

## Deviations from the design

- Review fix (privacy-reviewer, review.md #4): a link with a user name or password now returns null. Tightens design §5 rule 3 and stays inside its intent ("a link the app produced"); test case added to TC-05.
- Review fix (scope-guardian, review.md #1–#3): the heading is kept as an `<h2>` around the toggle button, `aria-controls` is set only while open, and the Open button has a white focus ring. Layout on 768px+ is a grid (`md:grid-cols-[1fr_auto]`) instead of the flex row the design sketched; same look.
- **Owner change 2026-12-10 (UI only): field visible from the start, no tap-to-open.** `GameLinkBox.tsx` rewritten without the toggle (no `aria-expanded`/`aria-controls`, no focus-on-open); the heading is a plain `<h2>` again (this also closes review.md #1 and #2 by removing their cause). Parser, copy, tests of the parser, `HomePage.tsx` unchanged. Browser script adapted (no click step; new checks "field and heading visible from the start" and "no autofocus on page load"; the toggle checks were removed). Result: build OK, Vitest 92/92, browser script 46/46, screenshots at 375 and 1280 px checked by eye; pipeline result below.
- Re-run after the review fixes (before the owner change): Vitest 92/92, build OK, browser script 48/48 (one earlier run 47/48, see review.md), `PIPELINE OK`.
