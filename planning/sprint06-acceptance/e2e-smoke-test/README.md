# F15 — End-to-end smoke test + acceptance check

| Field | Value |
|---|---|
| Sprint | S06 Acceptance |
| Status | `DONE` |
| Blueprint | §0 "Required end-to-end demonstration" steps 1–6, automated checks paragraph; §17 scope checklist |
| Depends on | F13 (all functional features) |
| Waiting for | — |
| Suggested branch | `feature/e2e-smoke-test` |
| Last updated | 2026-12-01 |

## Goal

One automated HTTP-level test walks §0 steps 1–5 with separate cookie jars (anonymous, host, guest, another signed-in player), and a recorded `/acceptance-check` run covers all six steps including the restart.

## Scope

- In: `HostGuestFlowIT` over real HTTP (random port) with CSRF bootstrap per jar; acceptance-check run with evidence in `implement.md`; README verification log update.
- Out: browser automation unless OD-08 c is approved.

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | §0 steps 1–5 (+ own assignment, feedback, host assessment) pass in `HostGuestFlowE2E` against the running stack, including stale confirm → 409 with no partial rows | E2E on request |
| AC-04 | The smoke module does not run in the default `mvn verify` / `scripts/precommit.sh` | pipeline |
| AC-02 | §0 step 6: `docker compose down` + `up -d` (no `-v`) keeps session and finished match; host and guest pages load; guest cookie still valid | `/acceptance-check` evidence |
| AC-03 | Every §17 checklist line `PASS` with evidence | `/acceptance-check checklist` |

## Decision log

- 2026-11-30 — Design drafted ([design.md](design.md)) on branch `feature/e2e-smoke-test` (stacked on Host skill assessment); waiting for Gate 1.
- 2026-11-30 — Gate 1 (spec) approved by the owner ("duyệt hết như đề xuất"): whole design as recommended (D-1 fresh game per run, step 1 on the seeded sample; D-2 no browser automation, OD-08 option c not taken now; D-3 separate module only with -Pe2e; D-4 run the step-6 restart without -v; D-5 keep leftover test games). Status `APPROVED`.
- 2026-11-30 — Plan and test cases written ([implement.md](implement.md): T01–T07, TC-01…TC-16); waiting for Gate 2.
- 2026-11-30 — Gate 2 (plan) approved by the owner ("duyệt hết như đề xuất"): tasks T01–T07 and test cases TC-01…TC-16 as written, including agent-derived TC-09 (player1 as the other signed-in player); build, run, acceptance check with the step-6 restart, review, then commit and push. Status `IN_PROGRESS`.
- 2026-11-30 — Build loop finished: smoke module, 12/12 against the running stack, step-6 restart PASS (host logs in again), §17 7 PASS + 2 owner checks; reviews 88/100 (no gate failed), scope and privacy no open high; one fix round; `scripts/precommit.sh` PIPELINE OK. Committed and pushed on the owner's request. Status `IN_REVIEW`.
- 2026-11-30 — Owner accepted that accounts log in again after a restart (gateway sessions in memory; §0 step 6 read as game + finished match + guest cookie surviving) — "duyệt hết như đề xuất".
- 2026-12-01 — Owner merged the pull requests #10–#15 into `main`. Browser checks run by Claude on the owner's request ("làm cho tôi luôn"): headless Chrome over the DevTools protocol on Windows against the WSL stack (scratch scripts, not in the repo); results in implement.md "Acceptance evidence". Status stays `IN_REVIEW` until the owner confirms `DONE`.
- 2026-12-01 — Gate 3: owner merged the pull request and confirmed `DONE` ("đã merge PR, xác nhận DONE cả 6 feature"). Status `DONE`.
