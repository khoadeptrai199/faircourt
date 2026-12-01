# F16 — Responsive + accessibility polish

| Field | Value |
|---|---|
| Sprint | S06 Acceptance |
| Status | `DONE` |
| Blueprint | §6 (touch targets, contrast, status text + color, navigation), §16 (breakpoints, page-state matrix, keyboard), §17 checklist ("Phone layout works at 320px+; loading, empty, permission, expired access and conflict states are readable") |
| Depends on | F12 |
| Waiting for | — |
| Suggested branch | `feature/responsive-a11y-polish` |
| Last updated | 2026-12-01 |

## Goal

Every screen works from 320px to desktop, every state is readable, colors pass contrast checks, and everything is keyboard-operable.

## Scope

- In: compact bottom navigation under 768px (`Tonight`, `My game`, host `Manage`, §6); measured contrast ratios for each token pair used for text (recorded, not assumed); focus styles; review of loading/empty/permission/expired/conflict states on every page; replace raw hex values in the home page SVGs with tokens where possible; carry over F00/AC-05 (home page visual check).
- Out: animations beyond what §6 allows ("quick and optional"); PWA (L-02).

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | All routes usable at 320, 375, 768 and 1280px without horizontal scroll | visual (screenshots or `NOT VERIFIED`) |
| AC-02 | Text/background token pairs meet WCAG 2.2 AA for their size; failures fixed or documented | contrast calculation recorded |
| AC-03 | All actions reachable and visible-focused by keyboard, incl. tap-to-swap | manual |
| AC-04 | Every page-state from §16 is reachable and readable | manual checklist |

## Decision log

- 2026-11-30 — Design drafted ([design.md](design.md)); contrast of all used token pairs computed; waiting for Gate 1.
- 2026-11-30 — Gate 1 (spec) approved by the owner ("duyệt hết như đề xuất"): D-1 bottom navigation stays in L-20 (deliberate deviation from §6); D-2 owner does the visual checks; D-3 contrast Vitest test; D-4 findings needing new copy or components are listed for the owner; D-5 accent rule in frontend-matching.md. Status `APPROVED`.
- 2026-11-30 — Code audit of all routes done; plan and test cases written ([implement.md](implement.md): T01–T09, TC-01…TC-06, owner list O-1…O-7); waiting for Gate 2.
- 2026-11-30 — Gate 2 (plan) approved by the owner ("duyệt hết như đề xuất"): T01–T09, TC-01…TC-06 incl. agent-derived TC-02, owner list O-1…O-7; build, review, commit and push, then stop and report. Status `IN_PROGRESS`.
- 2026-11-30 — Build loop finished: audit fixes T01–T08, contrast test, reviews (85/100, one high/medium refresh issue fixed), `scripts/precommit.sh` PIPELINE OK (Vitest 56), E2E smoke 12/12. AC-02 PASS; AC-01, AC-03, AC-04 NOT VERIFIED (owner browser checks). Committed and pushed. Status `IN_REVIEW`.
- 2026-11-30 — Owner decisions on O-1…O-8 applied (O-1 without new copy, see implement.md; O-2 reuse login text; O-8 borders; O-4, O-6 unchanged). Pipeline PASS.
- 2026-11-30 — Owner confirmed the O-1 handling (409 opens My game, no new copy).
- 2026-12-01 — Owner merged the pull requests #10–#15 into `main`. Browser checks run by Claude on the owner's request ("làm cho tôi luôn"): headless Chrome over the DevTools protocol on Windows against the WSL stack (scratch scripts, not in the repo); results in implement.md "Acceptance evidence". Status stays `IN_REVIEW` until the owner confirms `DONE`.
- 2026-12-01 — Gate 3: owner merged the pull request and confirmed `DONE` ("đã merge PR, xác nhận DONE cả 6 feature"). Status `DONE`.
