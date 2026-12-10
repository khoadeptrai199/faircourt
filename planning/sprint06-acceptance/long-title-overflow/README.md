# F25 — Long title overflow

| Field | Value |
|---|---|
| Sprint | S06 Acceptance |
| Status | `DONE` |
| Blueprint | §17 ("Phone layout works at 320px+") |
| Depends on | F08 (Create game; the "Games you host" list), F16 (Responsive + accessibility polish) |
| Waiting for | — |
| Suggested branch | `feature/long-title-overflow` |
| Last updated | 2026-12-10 |

Docs: [design.md](design.md) · [implement.md](implement.md) · [review.md](review.md)

## Goal

A host with a game that has a long title can use the home page on a phone: the page no longer scrolls sideways and the title can be read.

## Scope

- In: the "Games you host" list on the home page (`/`); a check that the same long title does not break the other pages on a phone (design D-2).
- Out: the two smaller phone issues found on the map at 320px (zoom buttons cover a marker, "₫" alone on a line; design D-3); new copy, new routes, backend changes; interaction tests on phones (dialogs, form submits).

## Acceptance criteria (draft until the design is APPROVED)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | With a long game title, the signed-in home page has no horizontal scroll at 320, 375, 768 and 1280px, and the whole title can be read | browser check (scripted, real Chrome) |
| AC-02 | The same long title causes no horizontal scroll on the other pages that show a game title, at 320 and 375px | browser check |
| AC-03 | Nothing else changes: all pages checked on 2026-12-09 still have no overflow and no button under 44px; the pre-commit pipeline is green | browser re-run + `bash scripts/precommit.sh` |

## Design notes

Found 2026-12-09 in the phone check of every page. Cause (measured): the list on the home page is a CSS grid; each row is a grid item that is not allowed to shrink below its content, and its title line is set to "no wrap" (`truncate`), so a long title makes the row 882px wide and the page 898px wide. Details and the fix in [design.md](design.md).

## Open decisions

| ID | Question | Status |
|---|---|---|
| D-1 | Long title: wrap onto more lines, or cut to one line with "…" | DECIDED (a) wrap, 2026-12-09 |
| D-2 | Also check the other pages with the long title and fix same-cause problems | DECIDED (a) yes, same cause only, 2026-12-09 |
| D-3 | Two other phone issues on the map at 320px: include here or later backlog | DECIDED (a) later backlog (L-27, L-28), 2026-12-09 |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-09 | Created after the phone check of every page found the home page overflow (898px at a 320px screen). Placed in S06 as F24 was; S06 reopens (`ACTIVE`) until it is `DONE` | conversation 2026-12-09 |
| 2026-12-09 | Design drafted ([design.md](design.md)); waiting for Gate 1 | /feature |
| 2026-12-09 | Owner answered the open decisions with the recommendations: D-1 (a) wrap the title, D-2 (a) check the other pages, fix same cause only, D-3 (a) map issues to the later backlog (added as L-27, L-28 in ROADMAP.md). Design approval itself (Gate 1) not yet given | conversation 2026-12-09 |
| 2026-12-09 | Gate 1 (spec) approved by the owner ("duyệt thiết kế, viết kế hoạch"): design.md with D-1 (a), D-2 (a), D-3 (a); placement in S06 accepted. Status APPROVED | conversation 2026-12-09 |
| 2026-12-09 | Plan written ([implement.md](implement.md)): T01–T07, TC-01…TC-07; waiting for Gate 2 | /feature |
| 2026-12-09 | Gate 2 (plan) approved by the owner ("duyệt kế hoạch, làm đi"): tasks T01–T07 and test cases TC-01…TC-07. Status IN_PROGRESS | conversation 2026-12-09 |
| 2026-12-09 | Built T01–T07: only `HomePage.tsx` changed (2 lines); before 898>320, after no overflow at 320/375/768/1280; 46 phone page loads clean; PIPELINE OK. Status IN_REVIEW | [implement.md](implement.md) |
| 2026-12-09 | Review: scope-guardian 3 low (stray text on implement.md line 1 and a missing newline fixed; one note accepted), privacy-reviewer no issues. Result PASSED; status stays IN_REVIEW, waiting for Gate 3 | [review.md](review.md) |
| 2026-12-10 | Gate 3 (result): owner merged PR #32 and confirmed DONE ("merged, mark long title overflow done"). Status DONE; S06 closed again | conversation 2026-12-10 |
