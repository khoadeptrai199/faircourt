# F16 design — Responsive + accessibility polish

Status: `APPROVED` (2026-11-30, by owner: all recommendations)

Branch: `feature/responsive-a11y-polish`, cut from `feature/e2e-smoke-test` (review base = that branch).

## 1. Summary

Today each page was built and checked on its own; nobody has walked all eleven routes at phone and desktop widths, and the colour contrast of the tokens has never been measured (only assumed).

After this feature:

- **Contrast measured and recorded** for every text/background token pair in use (§2 below — done at design time with the WCAG 2.2 formula), with a rule for the one pair that only passes for large text.
- **Code audit of all routes** against a fixed checklist (§5): no horizontal scroll from 320 px, touch targets ≥ 44 px, visible keyboard focus on every interactive element, labels, status as text + colour, and every §16 page state reachable with approved copy. Every finding is fixed in this feature **if it needs no new copy and no new component**; otherwise it is listed for the owner.
- **Owner walk-through** at 320, 375, 768 and 1280 px and keyboard-only, with a printed checklist (the agent has no browser tool in this environment, and Playwright was declined — smoke test design D-2).

No new route, no API change, no new dependency.

## 2. Contrast (WCAG 2.2, computed 2026-11-30 from `styles/tokens.css`)

| Text | Background | Ratio | Needed | Result | Where used |
|---|---|---|---|---|---|
| ink `#10202a` | background `#f7f8f4` | 15.60 | 4.5 | PASS | body text |
| ink | surface `#ffffff` | 16.64 | 4.5 | PASS | cards |
| white | action `#157b63` | 5.19 | 4.5 | PASS | primary buttons, hero, state card |
| action | surface | 5.19 | 4.5 | PASS | links, status badge text |
| action | background | 4.87 | 4.5 | PASS | links on page background |
| action | highlight `#ddf7e8` | 4.58 | 4.5 | PASS (narrow) | home "How it works" numbers |
| action-dark `#0f5e4b` | highlight | 6.81 | 4.5 | PASS | wait chip |
| ink | highlight | 14.69 | 4.5 | PASS | mint panels |
| ink | accent `#f9c94d` | 10.69 | 4.5 | PASS | yellow accents with dark text |
| white | error `#b64243` | 5.46 | 4.5 | PASS | danger buttons |
| error | surface | 5.46 | 4.5 | PASS | inline errors |
| error | error-soft `#fbe9e9` | 4.66 | 4.5 | PASS (narrow) | error banners |
| error | background | 5.11 | 4.5 | PASS | errors on page background |
| muted `#33424b` | surface | 10.39 | 4.5 | PASS | secondary text |
| white | muted | 10.39 | 4.5 | PASS | closed-game card |
| subtle `#4a5a63` | surface / background | 7.16 / 6.71 | 4.5 | PASS | labels |
| subtle | disabled `#e4e9e5` | 5.82 | 4.5 | PASS | disabled buttons |
| white | action-dark | 7.71 | 4.5 | PASS | hover states |
| **accent** | **action** | **3.33** | 3.0 large / 4.5 normal | **PASS only as large text** | home hero line "Keep playing." (42 px+ bold) |
| accent | surface | 1.56 | — | FAIL | must never be used as text on white (not used today) |

Rule added to the frontend notes: `text-accent` only on `bg-action` and only at ≥ 24 px regular / ≥ 18.66 px bold; never on light backgrounds. Non-text contrast (focus outline `action` on background 4.87 ≥ 3) PASS.

## 3. Blueprint references

- §6: "strong contrast, one primary action per screen, visible text labels alongside colored status, and 44px-ish touch targets"; "Verify foreground/background contrast against WCAG 2.2 when implementing; decorative yellows should not carry essential meaning on their own." "On mobile web: the MVP has `Tonight` and `My game`; the host gets a separate `Manage` entry."
- §16 route table (phone layout, desktop layout, empty/error states per route); "works without drag-and-drop" (tap-to-swap).
- §17 checklist line 8: "Phone layout works at 320px+; loading, empty, permission, expired access and conflict states are readable."
- §0: "Check 375px phone and desktop layouts visually when browser tooling is available."

## 4. API, data

None.

## 5. Audit checklist (applied to every route)

Routes: `/`, `/g/:publicCode`, `/g/:publicCode/join`, `/my/games/:gameId`, `/host/games/new`, `/host/games/:gameId`, `/host/games/:gameId/review`, `/login`, `/forgot-password`, `/reset-password`, `*`.

| # | Check | How (agent, by reading code) | Owner check |
|---|---|---|---|
| A1 | No horizontal page scroll at 320 px | fixed widths, `min-w-*`, long unbroken text (`break-words`/`truncate`), wide flex rows without wrap; the court carousel's own `overflow-x-auto` is intended | 320 / 375 px |
| A2 | Touch targets ≥ 44 px | every `<button>`, `<a>`, input, chip that acts | tap on a phone |
| A3 | Visible keyboard focus | every interactive element has a `focus-visible` style or uses `Button` | Tab through each page |
| A4 | Keyboard-only use | dialogs (Escape, focus in/out), tap-to-swap, radio groups | keyboard only |
| A5 | Labels | inputs have labels; icon-only buttons have names; headings in order | screen reader optional |
| A6 | Status = text + colour | `StatusBadge`, chips, warnings | — |
| A7 | Page states (§16) | each route's loading / empty / error / permission / expired / conflict state exists and uses approved copy | trigger each state once |
| A8 | Desktop layout | host board courts beside the pool at 768 px+, centred cards max widths as §16 | 768 / 1280 px |

Fix rule: an audit finding is fixed here when the fix uses existing tokens, components and approved copy. A finding that needs new copy, a new component or a layout change beyond the page's current design is listed in `implement.md` for the owner instead of being done silently.

## 6. Components

Only existing files change, as the audit finds (list in `implement.md`). Expected touch points: page frames (`max-w`, padding), `Button`, `PlayerChip`, `CourtCard`, host board carousel, dialogs (`ConfirmDialog`, `AssessPanel`), forms (`TextField`).

`.claude/rules/frontend-matching.md` gets the accent rule from §2 (rule text, not product behaviour).

### Copy

No new user-facing text planned. If the audit finds a missing label or state text, it is proposed to the owner, not added.

## 7. Security and privacy

No change to data shown or requested. The audit does not change which page calls which API.

## 8. Test plan (draft — exact cases at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-02 | contrast table above recomputed in a Vitest test from `tokens.css` values (fails if a token change breaks a used pair) | unit (Vitest, pure) |
| TC-02 | AC-01, AC-03, AC-04 | audit table per route (A1–A8) with finding + fix or "owner" | code review |
| TC-03 | AC-01 | owner: 320, 375, 768, 1280 px on every route, no horizontal scroll | owner visual |
| TC-04 | AC-03 | owner: keyboard only through login → host board → set level → review → confirm; join; My game feedback | owner manual |
| TC-05 | AC-04 | owner: trigger each §16 state once (list in `implement.md`) | owner manual |
| TC-06 | all | `scripts/precommit.sh`, E2E smoke (no regression) | pipeline |

## 9. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Bottom navigation (`Tonight`, `My game`, `Manage`) from §6 | (a) keep it in the later backlog as you decided on 2026-11-18 (L-20) · (b) build it now | **(a)**: you already moved navigation to L-20; today each page links home and the host reaches the board from "Games you host". Recorded as a deliberate deviation from §6 |
| D-2 | Who does the visual checks? | (a) you, with the checklist (agent has no browser here) · (b) add Playwright screenshots | **(a)**: Playwright was declined for now (smoke test D-2) |
| D-3 | A contrast unit test (TC-01) | (a) add it (pure Vitest, reads the token values) · (b) table only | **(a)**: cheap, catches a future token change |
| D-4 | Audit findings that need new copy or a new component | (a) list for you, fix later · (b) fix now with proposed copy | **(a)**: keeps "no unapproved additions" |
| D-5 | Accent rule in `frontend-matching.md` | add · skip | **add**: prevents the 1.56 pair |

## 10. Out of scope

- Bottom navigation (L-20, D-1).
- Animations, PWA (L-02), localisation.
- New screens or copy (D-4 items go back to you).
