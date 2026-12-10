# F25 implementation — Long title overflow

Design: [design.md](design.md) (`APPROVED` 2026-12-09: D-1 a wrap, D-2 a check other pages with the same cause, D-3 a map issues to the later backlog)

Branch: `feature/long-title-overflow` (cut from `main` at `c14c237`, 2026-12-09).

Plan status: approved at Gate 2 on 2026-12-09 ("duyệt kế hoạch, làm đi"); build started.

## Fixed facts used by the plan

| Item | Value | Where it comes from |
|---|---|---|
| Long-title game | title "Saturday evening doubles at the Phú Thọ indoor hall — a deliberately long title to check wrapping on phones", id `d8551edd-c483-42c1-9f2b-66d1df3aea17`, public code `NXKVZPTE`, state OPEN, 9 attendances, 2 matches | local database, read 2026-12-09 |
| Host login | `host@faircourt.local`, demo password from `.env.example` | `.env.example` |
| Frontend file to change | `frontend/src/features/home/HomePage.tsx`, component `HostedGameRow` (the `<li>` and the title `<p>`) | read 2026-12-09 |
| Browser | headless Chrome on Windows driven over the DevTools protocol (scratch Node script, not added to the repo, design A-1) | phone check of 2026-12-09 |
| Widths | 320, 375 (phone), 768, 1280 (grid with two columns) | design §9 |
| Measure | `document.documentElement.scrollWidth` against `clientWidth`; target size from `getBoundingClientRect` | same as the 2026-12-09 phone check |

## Tasks

Status: `TODO` | `DOING` | `DONE` | `SKIPPED (reason)`. Order matters: T01 before T02.

| Task | Covers | Description | Files | Status |
|---|---|---|---|---|
| T01 | AC-01 | Check the stack is healthy and the keep-alive for WSL is running. Run TC-07 (before the change): host signed in, `/` at 320px and 375px; expect `scrollWidth` 898 > `clientWidth`. Record the numbers. If it does not overflow, stop and report (the check could not see the fault) | none | `DONE` (2026-12-09) |
| T02 | AC-01 | In `HostedGameRow` change class names only: `<li>` gets `min-w-0`; the title `<p>` replaces `truncate` by `break-words`. No other line changes | `frontend/src/features/home/HomePage.tsx` | `DONE` (2026-12-09) |
| T03 | AC-01 | Run TC-01, TC-02, TC-03 and record the numbers (the dev server serves the edited file; if the page still shows the old behaviour, restart only the frontend service: `docker compose up -d --build frontend`) | none | `DONE` (2026-12-09) |
| T04 | AC-02 | Run TC-04: the long-title game on the public page, join page, host board, match review page and "My game" (a demo player who has an attendance in that game; the script tries `player1`…`player8`). Fix only a fault with the same cause (a grid or flex item that cannot shrink, or a no-wrap title); each fix is listed under Files and Deviations; anything else is reported, not fixed | `frontend/src/...` only if a same-cause fault is found | `DONE` (2026-12-09) |
| T05 | AC-03 | Re-run the 23-page phone check at 375px and 320px (TC-05) | none | `DONE` (2026-12-09) |
| T06 | AC-03 | Run `bash scripts/precommit.sh` with the stack up (TC-06). Stage only the changed files; check `.env` and `.idea/` are not staged | none | `DONE` (2026-12-09) |
| T07 | — | Fill "Commands executed" and "Acceptance evidence" with real results; set `IN_REVIEW` in the three status places | planning files | `DONE` (2026-12-09) |

## Test cases

Approved at Gate 2 together with the tasks. Oracle = measured value in real Chrome, or the design text. The numbers 898 and 882 come from the diagnosis of 2026-12-09 and are the before-state, not a promise about the after-state.

| TC | Covers | Layer | Given | When | Then | Oracle |
|---|---|---|---|---|---|---|
| TC-07 | AC-01 | browser, before the change (run first) | Original code; host signed in; the stack serves the long-title game | Open `/` at 320px and at 375px, wait for the list | `scrollWidth` is greater than `clientWidth` (expected 898); the row of the long-title game is wider than the screen. If not, the check is invalid: stop | design §1 (measured 2026-12-09) |
| TC-01 | AC-01 | browser | Fix applied; host signed in | Open `/` at 320px and at 375px | `scrollWidth` equals `clientWidth`; no element of the list ends right of the screen; the row text contains the whole title ("…a deliberately long title to check wrapping on phones"); "Manage" is visible in every row | design AC-01, §17 "320px+" |
| TC-02 | AC-01 | browser | Fix applied; host signed in | Open `/` at 768px and at 1280px | `scrollWidth` equals `clientWidth`; the list is still two columns (rows in a pair share a top edge); the long title wraps inside its column | design AC-01 |
| TC-03 | AC-01 | browser | Fix applied; host signed in; `/` open at 320px | In the page only (nothing saved), replace the long title text by one word of 90 letters with no spaces, then measure | `scrollWidth` equals `clientWidth`; the word breaks inside the row | design §7 (`break-words`) |
| TC-04 | AC-02 | browser | Fix applied; the long-title game; matching sign-in for each page (none for public and join; host for board and review; a demo player with an attendance for "My game") | Open `/g/NXKVZPTE`, `/g/NXKVZPTE/join`, `/host/games/d8551edd-c483-42c1-9f2b-66d1df3aea17`, `…/review`, `/my/games/d8551edd-c483-42c1-9f2b-66d1df3aea17` at 320px and 375px | Each page: `scrollWidth` equals `clientWidth`. If no demo player has an attendance in that game, "My game" is `NOT VERIFIED` for this reason | design AC-02 |
| TC-05 | AC-03 | browser | Fix applied (plus any T04 fix) | Re-run the 23-page phone check at 375px and 320px (anonymous 13, host 6, other player 4) | No page overflows; no button, link or field under 44px (checkboxes and the map excluded, as on 2026-12-09); no page shows "Something went wrong" | phone check of 2026-12-09 (all 46 loads clean except the home page of the host) |
| TC-06 | AC-03 | pipeline | Fix applied; stack up | `bash scripts/precommit.sh` | `PIPELINE OK` (Prettier, `mvn verify`, `format:check`, `npm test`, `npm run build`, no `.env` / `.idea/` staged) | `CLAUDE.md` 2026-11-16 |

Not covered by this feature (stated, not hidden): game cards on `/games` with this title (the long-title game is not listed, and listing it would change data), actions on the pages (buttons, dialogs, form submits), landscape, a real phone.

## Files

| File | Added / changed | Why |
|---|---|---|
| `frontend/src/features/home/HomePage.tsx` | changed | T02: `HostedGameRow`: `<li>` gets `min-w-0`; title `<p>` `truncate` replaced by `break-words` (2 lines changed, nothing else) |
| `planning/sprint06-acceptance/long-title-overflow/implement.md`, `README.md` | changed | evidence and status (`review.md` is added in review) |
| `planning/README.md`, `planning/sprint06-acceptance/SPRINT.md` | changed | status in one truth |

Deleted files: none (deletions need explicit owner consent).

## Commands executed

Only commands that were actually run, with their real result.

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-12-09 | WSL | `docker compose up -d --wait`; check 3 straight 200s on `/api/v1/public/venues` (T01) | PASS: 8/8 healthy |
| 2026-12-09 | Windows | `node f25-home.mjs … BEFORE` (scratch script, real Chrome over DevTools; host signed in; TC-07) | PASS as a before-check: 320px → page 898px wide (898>320), long-title row 882px; 375px → 898>375; 768px and 1280px no overflow (title cut to one line, height 24px) |
| 2026-12-09 | WSL / Windows | edit `HostedGameRow` (T02) | PASS: 2 lines changed |
| 2026-12-09 | Windows | `node f25-home.mjs … AFTER tc03` (TC-01, TC-02, TC-03) | PASS: 320px 320=320, row 288px, title 96px high (wrapped); 375px 375=375, row 343px, 72px; 768px 753=753, two columns kept (tops 804/804, lefts 24/385), 72px; 1280px 1265=1265, 48px; "Manage" visible in the long-title row at every width; 90-letter word: 320=320 and 375=375 |
| 2026-12-09 | Windows | `node f25-pages.mjs` (TC-04): long-title game on public page, join, host board, match review, My game (`player1`, state LEFT) at 320px and 375px | PASS: no overflow on any of the 10 loads, no "Something went wrong". Title text is shown on the public page and the host board; the join, review and My game pages do not show the title, so there no overflow is expected |
| 2026-12-09 | Windows | `node mobile-all.mjs` (TC-05): 23 pages × 375px and 320px | PASS: 46 loads, 0 overflow, 0 targets under 44px, 0 error panels (the home page of the host no longer overflows) |
| 2026-12-09 | WSL | `bash scripts/precommit.sh` with the stack up (TC-06) | PASS: `PIPELINE OK` (2 min 39 s), step 5/6 no `.env` / `.idea/` staged, step 6/6 no applied migration touched |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | TC-07, TC-01, TC-02, TC-03 | `PASS` | before: 898>320 and 898>375; after: no overflow at 320, 375, 768, 1280; title wraps (96px at 320px); 90-letter word stays inside; two columns kept at 768px and above |
| AC-02 | TC-04 | `PASS` | public page and host board (the two pages that show the title) plus join, review and My game: no overflow at 320px and 375px; no same-cause fault found, so no other file changed |
| AC-03 | TC-05, TC-06 | `PASS` | 46 page loads clean (0 overflow, 0 targets under 44px); `PIPELINE OK` |

## Deviations from the design

- none. T04 found no same-cause fault on the other pages, so only `HomePage.tsx` changed.

Not verified (stated in the plan): game cards on `/games` with this title (the game is not listed), page actions and dialogs, landscape, a real phone. The scripts are scratch files outside the repository (design A-1); the numbers above are the record.
