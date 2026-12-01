# F14 — Host skill assessment

| Field | Value |
|---|---|
| Sprint | S05 Player loop |
| Status | `DONE` |
| Blueprint | §4 (observation after 2–3 games; `SELF_REPORTED`, `OBSERVED`, `CONFIRMED`; no automatic downgrade), §12 (`skill_assessment`, `player_profile.current_band`, `band_status`), §13 (`POST /host/sessions/{sessionId}/assessments`) |
| Depends on | F06 |
| Waiting for | — |
| Suggested branch | `feature/host-assessment` |
| Last updated | 2026-12-01 |

## Goal

The host records a short private observation for a player in this session and confirms or adjusts their band; the next suggestion uses the new band.

## Scope

- In: POST with target attendance, `band` 1–4, status `OBSERVED` or `CONFIRMED`, optional `note` ≤ 300; one transaction inserting `skill_assessment` (source HOST, reviewer = host) and updating the profile; board action.
- Out: player-facing profile and review requests (§6 "Player profile — later"); automatic band changes from results (§4 forbids).

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Host → 201; profile band and status updated; board shows them | IT |
| AC-02 | Non-host → 403; target not in this session → 404 | `AccessMatrixIT` |
| AC-03 | Band outside 1–4, note > 300 → 400 | IT |
| AC-04 | Note and band never appear in public or `/me` responses | `JsonAllowlist` (existing tests stay green) |
| AC-05 | Attendance `LEFT` or game `CLOSED` → 409, nothing written | IT |
| AC-06 | Board "Set level" panel works on a phone and with the keyboard only; chip shows the new level and Observed/Confirmed | Vitest + visual |

## Design notes

- `players/SkillAssessmentService`, `players/HostAssessmentController`. Can be pulled into S03 if there is room (depends only on F06).

## Decision log

- 2026-11-30 — Design drafted ([design.md](design.md)) on branch `feature/host-assessment` (stacked on Match-fit feedback); AC-05 (LEFT / closed → 409) and AC-06 (board panel, phone + keyboard) proposed; waiting for Gate 1.
- 2026-11-30 — Gate 1 (spec) approved by the owner ("duyệt hết như đề xuất"): whole design as recommended (D-1 playmatch answers, player-service writes; D-2 note only; D-3 all states except LEFT; D-4 closed game 409; D-5 note optional; D-6 503 without retry on timeout; D-7 Observed/Confirmed tag on the board; D-8 copy table). Status `APPROVED`.
- 2026-11-30 — Plan and test cases written ([implement.md](implement.md): T01–T07, TC-01…TC-17); waiting for Gate 2.
- 2026-11-30 — Gate 2 (plan) approved by the owner ("duyệt hết như đề xuất"): tasks T01–T07 and test cases TC-01…TC-17 as written, including agent-derived TC-05; build, full-flow test, review, then commit and push as for the previous features. Status `IN_PROGRESS`.
- 2026-11-30 — Build loop finished: player-service + playmatch + gateway + frontend built; two review rounds (80 → 91/100; round-2 medium fixed after it), scope and privacy reviews no open high/medium (findings in [review.md](review.md)); `scripts/precommit.sh` PIPELINE OK; full-flow script E2E OK 15/15. AC-01…AC-05 PASS, AC-06 NOT VERIFIED (owner browser check TC-16). Committed and pushed on the owner's request. Status `IN_REVIEW`.
- 2026-11-30 — Owner approved the status group label "How sure are you?" (review finding 6, option A); added to `copy/en.ts` and the design copy table.
- 2026-12-01 — Owner merged the pull requests #10–#15 into `main`. Browser checks run by Claude on the owner's request ("làm cho tôi luôn"): headless Chrome over the DevTools protocol on Windows against the WSL stack (scratch scripts, not in the repo); results in implement.md "Acceptance evidence". Status stays `IN_REVIEW` until the owner confirms `DONE`.
- 2026-12-01 — Gate 3: owner merged the pull request and confirmed `DONE` ("đã merge PR, xác nhận DONE cả 6 feature"). Status `DONE`.
