# S06 — Acceptance

| Field | Value |
|---|---|
| Status | `DONE` |
| Goal | The §0 end-to-end demonstration passes with evidence, the UI works from 320px to desktop, and CI runs the tests |
| Gate | §0 "Required end-to-end demonstration" steps 1–6 and every line of the §17 "Scope acceptance checklist" `PASS` with evidence |
| Blueprint | §0, §6, §7, §16, §17 |
| Started / finished | 2026-11-30 / 2026-12-10 (first closed 2026-12-01, reopened 2026-12-02 for F24, closed 2026-12-04, reopened 2026-12-09 for F25, closed 2026-12-10) |

## Features

| ID | Feature | Status |
|---|---|---|
| F15 | [End-to-end smoke test + acceptance check](e2e-smoke-test/README.md) | `DONE` |
| F16 | [Responsive + accessibility polish](responsive-a11y-polish/README.md) | `DONE` |
| F17 | [CI pipeline](ci-pipeline/README.md) | `DONE` |
| F24 | [CI dependency cache](ci-dependency-cache/README.md) | `DONE` |
| F25 | [Long title overflow](long-title-overflow/README.md) | `DONE` |

## Demo at sprint end

Run `/acceptance-check all` and walk the §0 six steps in two browsers (host + private window guest), including `docker compose down` / `up -d` without `-v`.

## Gate evidence

| Gate item | Result | Evidence |
|---|---|---|
| §0 steps 1–5 | PASS (HTTP-level, not a browser run; steps 2–5 on a fresh game per run — design D-1, D-2) | `HostGuestFlowE2E` 11/11 twice (End-to-end smoke test, 2026-11-30) |
| §0 step 6 (restart without -v) | PASS (host must log in again; pages checked by HTTP, not rendered) | End-to-end smoke test implement.md, 2026-11-30 |
| §17 checklist | 8 PASS, 1 NOT VERIFIED accepted by the owner (line 9, two-minute demo skipped, 2026-12-01) | End-to-end smoke test implement.md (line 8 PASS by browser check 2026-12-01) |
| CI runs backend tests and frontend build (§17) | PASS | CI pipeline implement.md: runs 46393905253 (green) and 46565098913 (failing-format check), 2026-12-01; with the dependency cache (F24): PR runs #24–#27 and their main push runs green, 2026-12-02…2026-12-03 (CI dependency cache implement.md) |

## Notes and retro

- 2026-12-01 — Owner accepted skipping the two-minute demo (§17 line 9 stays `NOT VERIFIED`) and closed S06 ("chấp nhận bỏ qua demo, đóng S06"). All MVP sprints (S00–S06) are `DONE`.
- 2026-12-02 — Reopened (`ACTIVE`): owner added F24 CI dependency cache to S06 after a CI 429 rate-limit failure from Maven Central. Gate evidence above stays valid; S06 closes again when F24 is `DONE`.
- 2026-12-04 — Closed again (`DONE`): owner merged PR #29 and confirmed F24 CI dependency cache `DONE` ("merged, mark ci dependency cache done"). Known limit kept: a run right after a `pom.xml` change still downloads from Maven Central and can hit a 429 (Maven retry would be a new decision).
- 2026-12-09 — Reopened (`ACTIVE`): the phone check of every page found the home page scrolling sideways with a long game title (page 898px on a 320px screen). F25 Long title overflow added to S06 as F24 was; S06 closes again when F25 is `DONE`. Placement in S06 accepted with the Gate 1 approval of F25 (2026-12-09).
- 2026-12-10 — Closed again (`DONE`): owner merged PR #32 and confirmed F25 Long title overflow `DONE` ("merged, mark long title overflow done"). Gate evidence above stays valid. Known limits kept as later backlog: L-27, L-28 (map at 320px).
