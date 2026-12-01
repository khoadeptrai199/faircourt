# S06 — Acceptance

| Field | Value |
|---|---|
| Status | `ACTIVE` |
| Goal | The §0 end-to-end demonstration passes with evidence, the UI works from 320px to desktop, and CI runs the tests |
| Gate | §0 "Required end-to-end demonstration" steps 1–6 and every line of the §17 "Scope acceptance checklist" `PASS` with evidence |
| Blueprint | §0, §6, §7, §16, §17 |
| Started / finished | — |

## Features

| ID | Feature | Status |
|---|---|---|
| F15 | [End-to-end smoke test + acceptance check](e2e-smoke-test/README.md) | `IN_REVIEW` |
| F16 | [Responsive + accessibility polish](responsive-a11y-polish/README.md) | `IN_REVIEW` |
| F17 | [CI pipeline](ci-pipeline/README.md) | `IN_PROGRESS` |

## Demo at sprint end

Run `/acceptance-check all` and walk the §0 six steps in two browsers (host + private window guest), including `docker compose down` / `up -d` without `-v`.

## Gate evidence

| Gate item | Result | Evidence |
|---|---|---|
| §0 steps 1–5 | PASS (HTTP-level, not a browser run; steps 2–5 on a fresh game per run — design D-1, D-2) | `HostGuestFlowE2E` 11/11 twice (End-to-end smoke test, 2026-11-30) |
| §0 step 6 (restart without -v) | PASS (host must log in again; pages checked by HTTP, not rendered) | End-to-end smoke test implement.md, 2026-11-30 |
| §17 checklist | 7 PASS, 2 NOT VERIFIED (320 px layout, two-minute demo: owner) | End-to-end smoke test implement.md |

## Notes and retro
