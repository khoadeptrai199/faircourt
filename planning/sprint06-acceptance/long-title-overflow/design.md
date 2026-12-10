# F25 design — Long title overflow

Status: `APPROVED` (2026-12-09, by owner)

## 1. Summary

Now: on the signed-in home page, a game with a long title makes the "Games you host" list wider than the phone screen. Measured 2026-12-09 on a 320px and a 375px phone view: the page is 898px wide, so it scrolls sideways and the hero card is pushed left of a mostly empty page.

After: the list row stays inside the screen. The title wraps onto more lines (D-1 a) and every row keeps its "Manage" button. Nothing is added: no new component, route, string or file.

Why it happens (measured, not guessed): the list `<ul>` is a CSS grid. A grid column sized `1fr` cannot get narrower than the widest unbreakable content of its row unless the row says it may shrink. The row `<li>` does not say that (no `min-w-0`), and its title line uses `truncate`, which forbids wrapping. So the row takes the full width of the title (882px). The same grid also has two columns from 768px up, so the fault can show on a desktop window too.

Reused: the existing `HostedGameRow` in `features/home/HomePage.tsx` only. Other places that show a game title (public game page, discovery cards) already wrap and were fine in the phone check.

## 2. Blueprint references

- §17 scope checklist: "Phone layout works at 320px+; loading, empty, permission, expired access and conflict states are readable."
- §6 (design goal): "44px-ish touch targets" (must stay true after the change).

Blueprint is silent on how a long title is shown; see D-1.

## 3. API contract

None. No route is added or changed.

## 4. Data and transactions

None. No migration. The title of a game is not limited by the blueprint beyond a non-blank string, so long titles are valid data.

## 5. Domain rules and state transitions

None.

## 6. Backend components

None.

## 7. Frontend

- Route and data request: `/`, `GET /host/games` (unchanged).
- Components: `HostedGameRow` in `frontend/src/features/home/HomePage.tsx`. Planned change (class names only):
  - the `<li>`: add `min-w-0` so it may shrink to the column width;
  - the title `<p>`: replace `truncate` by `break-words` (D-1 a) so a title wraps and even a single very long word breaks inside the row;
  - if D-1 is (b): keep `truncate` and add only `min-w-0` on the `<li>`.
- States: loading / empty / success / error unchanged; only the success rows change.
- Layout at 320–767px: one column; title wraps; the "Manage" button stays on the right when it fits, otherwise on its own line (the row already allows this with `flex-wrap`).
- Layout at 768px+: two columns as now; a long title wraps inside its column.

### Copy

No new or changed text.

| Key | Text | Source (§ quote) or NEW | Approved |
|---|---|---|---|
| — | — | — | — |

## 8. Security and privacy checklist

- [x] No identity, route, response or cookie change (CSS class change only)
- [x] No new data shown to anyone: the same title is shown to the same signed-in host
- [x] No new dependency, file or copy

## 9. Test plan

All checks run in real Chrome (headless) against the running stack. The browser script is a scratch file, not added to the repository (assumption A-1). The local database already holds a game with a long title ("Saturday evening doubles at the Phú Thọ indoor hall — a deliberately long title to check wrapping on phones"); no test data is created.

| TC | Covers | Case (given / when / then) | Layer |
|---|---|---|---|
| TC-01 | AC-01 | Given the host is signed in and hosts the long-title game, when `/` is opened at 320px and 375px, then the page width equals the screen width and the full title text is present in the row | browser |
| TC-02 | AC-01 | Same as TC-01 at 768px and 1280px (two-column grid): no overflow; both columns still fill the width | browser |
| TC-03 | AC-01 | Given the same page, when the title text is replaced in the page by one 90-character word with no spaces, then there is still no horizontal scroll at 320px (in-page edit only, nothing saved) | browser |
| TC-04 | AC-02 (if D-2 a) | Given the long-title game, when its public page, join page, host board, match review page and "My game" (a player who has an attendance in it) are opened at 320px and 375px, then none scrolls sideways | browser |
| TC-05 | AC-03 | Given the fix, when the 23 pages of the 2026-12-09 phone check are re-run at 375px and 320px, then no page overflows and no button is under 44px | browser |
| TC-06 | AC-03 | Given the fix, when `bash scripts/precommit.sh` runs with the stack up, then `PIPELINE OK` | pipeline |
| TC-07 | AC-01 | Before the change, TC-01 is run once and must FAIL (898px > 320px), so the check proves it can see the fault | browser |

## 10. Open decisions and assumptions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 (DECIDED (a), 2026-12-09) | How is a long game title shown in "Games you host" on a phone? | (a) Wrap onto more lines, as every other page does. (b) One line cut with "…", as the code intended; the full title cannot be read on the phone | (a): titles of several games can start the same way ("E2E smoke …", "Demo game - …"), and a cut title would hide the part that tells them apart |
| D-2 (DECIDED (a), 2026-12-09) | Also test the long title on the other pages that show it (public page, join, host board, match review, My game) and fix problems with the same cause? | (a) Yes; fixes limited to the same cause, each one listed in `implement.md` and the review. (b) Home page only | (a): the host board and My game were not checked with a long title on 2026-12-09, so the same fault could be there |
| D-3 (DECIDED (a), 2026-12-09) | Two smaller phone issues seen on the map at 320px: the zoom buttons cover one marker, and "₫" sits alone on a line in the price. Fix them here? | (a) No; add them to the later backlog (L-27, L-28). (b) Include them in this feature | (a): different pages and causes; the owner asked for the overflow only |
| A-1 | The browser script stays outside the repository (a scratch file); the results are recorded in `implement.md` | — | — |

## 11. Out of scope

- Map zoom buttons covering a marker, price "₫" alone on a line → L-27, L-28 in the later backlog (D-3 a).
- Phone checks of actions (Approve, Reject, Start, Finish, dialogs, form submits, My game while assigned or playing) → not covered; need test data the owner has not approved.
- Limiting the length of a game title in the create form → not asked; would be a product decision.
