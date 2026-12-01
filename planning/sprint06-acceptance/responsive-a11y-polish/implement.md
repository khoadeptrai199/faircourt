# F16 implementation — Responsive + accessibility polish

Design: [design.md](design.md) (`APPROVED` 2026-11-30)

Branch: `feature/responsive-a11y-polish`, cut from `feature/e2e-smoke-test` (review base = that branch).

Audit (read-only code audit of all 11 routes, 2026-11-30, by reading the code; nothing checked in a browser) → the fixes below. Only existing files change; no new copy, no new component (inline SVG icons inside existing files are not new components).

## Tasks

| Task | Covers | Description | Status |
|---|---|---|---|
| T01 | AC-01 | **No overflow at 320 px.** Long unbroken text wraps (`[overflow-wrap:anywhere]` + `min-w-0`): `PlayerChip` name, `CourtCard` team names, `GameHero` title and venue, `GameStrip` title. `GameHero` phone time card: `flex-wrap` and `text-[28px] min-[360px]:text-[34px]`. `PlayerSlotButton`: keep room for the check icon (`pr-10`). | `DONE` |
| T02 | AC-01, AC-03 | **Touch targets ≥ 44 px.** `Logo` link `min-h-11`; "Forgot password?" (`LoginPage`) and "I have a code" (`ForgotPasswordPage`) links `inline-flex min-h-11 items-center`. | `DONE` |
| T03 | AC-02 | **Non-text contrast.** Input and choice borders `border-ink/25` (~1.7:1) → a value reaching ≥ 3:1 on white (computed and recorded): `TextField`, `QuestionStep`, `CreateGamePage` choices, `AssessPanel` textarea. | `DONE` |
| T04 | AC-03 | **Selection not by colour only.** Inline check mark (SVG, `aria-hidden`) on the chosen answer in `QuestionStep` and the chosen court count / format in `CreateGamePage` (same look as the review page's check). | `DONE` |
| T05 | AC-03 | **Keyboard and focus.** Host board: after an attendance or match change (incl. 409) use `refreshBoard()` instead of `reload()` (no "Loading…" flash, scroll and focus kept); when the row's button is gone, move focus to that list's heading (`tabIndex={-1}`). `AssessPanel`: Escape does nothing while saving (`preventDefault`). `ConfirmDialog`: `aria-describedby` on its body text. | `DONE` |
| T06 | AC-04 | **State handling with existing copy.** `useAsync.refresh`: a failed refresh keeps the last data and exposes `refreshError` (page shows the existing `ErrorBanner` small, above the kept content) — My game polling and host board refresh no longer wipe the page on one network blip. My game feedback 401 → existing `myGame.expired` view. Create game submit 401 → redirect to login (as other pages). Home: account-check error → existing `ErrorBanner`; hosted games 401 → login. Join page: if the game summary says closed / unknown, show the existing `publicGame.closedNote` / not-found view before step 1. Match review: after a 409, Confirm disabled until "Refresh suggestions". | `DONE` |
| T07 | AC-01, AC-04 | **Layout and headings.** Host board at 768 px: courts `md:grid-cols-1 lg:grid-cols-2`, court actions `lg:flex-row` (not `md`). Home: hero `h1` first in the DOM, "Games you host" after it. My game and not-found header width aligned with the 720 px content. | `DONE` |
| T08 | AC-02 | **Contrast test + rule.** Vitest `styles/contrast.test.ts`: WCAG formula over the token values (read from `tokens.css` text) for every pair in the design table incl. the new border value; fails if a used pair drops below its threshold. `.claude/rules/frontend-matching.md`: accent rule (design D-5). | `DONE` |
| T09 | all | **Validate + owner checklist.** `scripts/precommit.sh`, E2E smoke (`-Pe2e`, no regression); write the owner checklist (TC-03…TC-05) into this file; fresh-session reviews; `review.md`; commit and push. | `DONE` |

### Listed for the owner (D-4: need new copy, a component, or a decision — not done here)

| # | Where | Finding | Needs |
|---|---|---|---|
| O-1 | `JoinButton` (public page) | A signed-in member who gets 409 "already joined" or 401 "session expired" sees only "Something went wrong." | new copy (e.g. "You've already joined. Open My game.") |
| O-2 | `ForgotPasswordPage`, `ResetPasswordPage` | 429 (too many tries) falls to the generic error | new copy (login already has one) |
| O-3 | Host board and review 403 view | §16 asks for a link to the public page; the 403 answer carries no public code (owner decision 2026-11-26: link home) | already decided — no change; listed so §16 deviation stays visible |
| O-4 | `AssessPanel` level group | named by the dialog title ("Level for {name}"); a separate "Level" label would be clearer | new copy (optional) |
| O-5 | Public page width | main is 1080 px (two-column hero approved 2026-11-18) vs the ~720 px player maximum in §16 | already approved — listed only |
| O-6 | Loading / error states without an `h1` (public page, create game, review) | minor; adding a heading means new copy | new copy (optional) |
| O-7 | Bottom navigation (§6) | kept in L-20 (D-1) | — |
| O-8 | review page unselected ring `ink/15`, level pill border `ink/20` | below 3:1 non-text contrast (decorative / outside T03) | owner decision |

## Test cases

| TC | Covers | Layer | Given / When | Then | Oracle |
|---|---|---|---|---|---|
| TC-01 | AC-02 | unit (Vitest) | token values from `tokens.css` | every pair in the design §2 table + the new border pair ≥ its threshold (4.5 text, 3.0 large text / non-text); accent on surface listed as "must not be used" | WCAG 2.2 formula (design §2) |
| TC-02 | AC-04 | unit (Vitest) | `useAsync`-free pure helper for "refresh failed" view state (if extracted) or the existing card helpers | a refresh error keeps the last data | `agent-derived` |
| TC-03 | AC-01 | owner | every route at 320, 375, 768, 1280 px (list with test data: long name guest "Nguyễn-Thị-Hoàng-Phương-Anh-very-long-name", long game title) | no horizontal page scroll; text wraps; court carousel scrolls on its own | §17 line 8 |
| TC-04 | AC-03 | owner | keyboard only: login → home → create game → host board (approve, set level, Escape) → suggest → review (tap-to-swap with Space/Enter) → confirm → start/finish (dialog); guest join; My game feedback | every control reachable, focus always visible, focus never lost to the page top after an action | §6, §16 |
| TC-05 | AC-04 | owner | trigger once: loading, empty, 403 (other account on host board), expired guest (delete guest cookie), 409 (stale review confirm), network error (stop playmatch-service for a moment, then start it) | each shows readable text; My game keeps the last card during a short outage | §16 states |
| TC-06 | all | pipeline | `scripts/precommit.sh`; E2E smoke `-Pe2e` | PASS; 12/12 | regression |

## Files

| File | Added / changed | Why |
|---|---|---|
| `frontend/src/components/{Logo,PlayerChip,CourtCard,TextField,ConfirmDialog}.tsx` | changed | T01–T05 |
| `frontend/src/features/public-game/GameHero.tsx`, `features/host-board/{GameStrip,HostBoardPage,AssessPanel,CourtActions}.tsx`, `features/match-review/{PlayerSlotButton,MatchReviewPage}.tsx` | changed | T01, T05–T07 |
| `frontend/src/features/join/{QuestionStep,JoinPage}.tsx`, `features/create-game/CreateGamePage.tsx` | changed | T03, T04, T06 |
| `frontend/src/features/{login/LoginPage,password-reset/ForgotPasswordPage}.tsx` | changed | T02 |
| `frontend/src/features/home/HomePage.tsx`, `features/my-game/{MyGamePage,FeedbackCard}.tsx`, `routes/AppRoutes.tsx` (not-found header) | changed | T06, T07 |
| `frontend/src/hooks/useAsync.ts` | changed | T06 (`refreshError`, keep data) |
| `frontend/src/styles/contrast.test.ts` | added | T08 |
| `frontend/src/hooks/useAsync.test.ts` | added | T06 / TC-02 |
| `.claude/rules/frontend-matching.md` | changed | T08 |
| `planning/sprint06-acceptance/responsive-a11y-polish/review.md` | added | T09 |

Deleted files: none. No new library, no new copy, no backend change.

## Owner checklist (TC-03 … TC-05)

Use http://localhost:9091 with the stack running. Make a test game with a guest called `Nguyễn-Thị-Hoàng-Phương-Anh-very-long-name` and a long game title.

1. **Widths (TC-03)** — in the browser's device toolbar, 320, 375, 768 and 1280 px, on each route: `/`, `/g/{code}`, `/g/{code}/join`, `/my/games/{id}`, `/host/games/new`, `/host/games/{id}`, `/host/games/{id}/review`, `/login`, `/forgot-password`, `/reset-password`, `/nope`. Pass = no sideways page scroll; long name and title wrap; the court row on the host board may scroll by itself.
2. **Keyboard only (TC-04)** — Tab / Shift+Tab / Space / Enter / Escape: log in → home → create game → host board (approve, Set level, Escape) → Suggest → review (pick two players with Space to swap) → Confirm → Start / Finish (dialog). Guest: join, My game feedback. Pass = focus always visible; after an action focus stays on the button or moves to the list heading, never jumps to the page top.
3. **States (TC-05)** — trigger once: loading (slow network in DevTools), empty board, 403 (another account opens the host board), expired guest (delete the `fc_guest` cookie, then wait for the 15 s update on My game), 409 (two tabs: confirm the same lineup twice), short outage (`docker compose stop playmatch-service`, wait 20 s on My game, then `docker compose start playmatch-service`). Pass = each shows readable text; during the outage My game keeps the last card with an error banner; expired guest shows "Check in again…".

## Commands executed

| Date | Machine | Command | Result |
|---|---|---|---|
| 2026-11-30 | WSL | contrast calculation (python3, WCAG formula over `tokens.css`) | done (design §2) |
| 2026-11-30 | Windows | `git switch -c feature/responsive-a11y-polish` | PASS |
| 2026-11-30 | WSL (agent, read-only) | code audit of all 11 routes | 30+ findings → T01–T08, O-1…O-7 |
| 2026-11-30 | WSL (implementer) | `docker compose run --rm --no-deps frontend sh -c "npm run format && npm run format:check && npm test && npm run build"`; `bash scripts/precommit.sh`; smoke `-Pe2e` | PASS (54 tests); PIPELINE OK; 12/12 |
| 2026-11-30 | WSL (after review fixes: 401/403/404 on refresh replace the page; focus target cleared on error; no polling after feedback 401; login `next` on home) | frontend format + `bash scripts/precommit.sh` + smoke `-Pe2e` | PIPELINE OK, Vitest 56 passed; `HostGuestFlowE2E` 12/12 |

## Acceptance evidence

| AC | Check | Result | Evidence |
|---|---|---|---|
| AC-01 | T01, T02, T07 by code; TC-03 | `PASS` | 2026-12-01, headless Chrome (DevTools protocol, Windows) against the WSL stack, scratch scripts not in the repo: every route (`/`, `/g/{code}`, join, `/my/games/{id}` pending / assigned / feedback, `/host/games/new`, host board with a pending guest / empty / 403, review, `/login`, `/forgot-password`, `/reset-password`, `/nope`) at 320, 375, 768 and 1280 px had no sideways page scroll (`scrollWidth <= clientWidth`); the long guest name and long title wrap (screenshots checked); the court row scrolls by itself |
| AC-02 | TC-01 | `PASS` | `styles/contrast.test.ts` (23 tests) in the pipeline: all used text pairs ≥ 4.5, accent on action ≥ 3 (large only), new input border `ink/55` 3.80:1 on white / 3.56:1 on background, focus outline ≥ 3 |
| AC-03 | T04, T05 by code; TC-04 | `PASS` (partial) | 2026-12-01, same setup: on the host board, 26 Tab stops each showed a visible focus style and were all >= 44 px high; the assess dialog took focus, and Escape returned it to "Set level". NOT VERIFIED: the full keyboard walk (create game, swap with Space on review, Start / Finish dialog, guest join by keyboard only) |
| AC-04 | T06 by code; TC-02 `PASS`; TC-05 | `PASS` | 2026-12-01, same setup: loading ("Loading…" on a slow network), empty board ("No players ready yet."), 403 ("You don't manage this game."), 409 from two tabs ("This lineup changed. Refresh suggestions"), playmatch-service stopped for 20 s (My game kept the last card and showed "Something went wrong." with "Try again"), guest cookie deleted ("Check in again and tell the host to remove your old entry." after 13.3 s) |

## Deviations from the design

- **Refresh failures (review fix):** a failed background refresh keeps the last data only for network / server errors. A 401, 403 or 404 replaces the page (login, expired, forbidden or not-found view), so no private board or own card stays on screen after access ended. T06 first said "keeps the last data" for every failure.
- **Extra test file:** `frontend/src/hooks/useAsync.test.ts` (TC-02).
- **Extras inside listed files:** `AssessPanel` unselected choice border also `/55`; `PlayerSlotButton` `pr-10` always (no layout shift) and `bg-surface`; `FeedbackCard` `onExpired` prop; focus fallback finds the list by its label (PlayerList not in the Files table); match review disables Confirm only on the court that got the 409.
- **Rule file:** besides the accent rule (D-5) the line also records the `border-ink/55` border rule from T03/T08.
- **Open (low):** review-page unselected ring `ink/15` and the level pill border `ink/20` stay below 3:1 (decorative / outside T03) → added to the owner list as O-8.

## Owner decisions on the open list (2026-11-30)

- **O-1:** owner chose a new "already joined" message; while building it turned out that joining again answers **200** (already handled: it opens My game) and a **409** means the member was marked Left or the game closed at that moment. So no new text was added: on 409 the page opens My game (which shows "You left this game."), on 401 it goes to login with `next`. Owner to confirm.
- **O-2:** forgot-password and reset-password pages show the login page's existing "Too many attempts. Try again later." on 429.
- **O-8:** review-page unselected ring and level-pill border now `ink/55` (≥ 3:1).
- **O-4, O-6:** left as they are.
- Check: `bash scripts/precommit.sh` → PIPELINE OK (Vitest 56), 2026-11-30, WSL.
