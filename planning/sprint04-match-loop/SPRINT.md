# S04 — Match loop

| Field | Value |
|---|---|
| Status | `DONE` |
| Goal | Host gets explained suggestions, swaps players, confirms a court, starts and finishes it; the next suggestion respects who waited |
| Gate | §17 step 3: "correct DB state and `409` on an unavailable player/court; no partial match rows". §17 checklist: "Suggestions do not persist; confirm persists exactly one four-player, two-team planned match"; "Court and player cannot be assigned twice while unfinished; finish/cancel releases both"; "Second round accounts for time spent waiting; host can always override a suggestion" |
| Blueprint | §5, §11, §12, §13, §14, §15, §16 |
| Started / finished | 2026-11-26 / 2026-12-01 (gate table filled) |

## Features

| ID | Feature | Status |
|---|---|---|
| F09 | [Match suggestions](match-suggestions/README.md) | `DONE` |
| F10 | [Match confirm + tap-to-swap](match-confirm/README.md) | `DONE` |
| F11 | [Match start / finish / cancel](match-lifecycle/README.md) | `DONE` |

## Why this order

F09 is read-only: it connects the existing pure matcher to real data (snapshot assembler, partner history). F10 is the hardest feature in the MVP (multi-row transaction, row lock, 409 mapping, concurrency test). F11 reuses F10's transaction pattern.

## Demo at sprint end

1. Host taps "Suggest matches": two courts with reason tags; DB row counts unchanged.
2. Host swaps the guest into Court 1, confirms → match `PLANNED`; tries to confirm a stale suggestion → "This lineup changed. Refresh suggestions".
3. Host starts and finishes Court 1; the next suggestion prefers the players who sat out.

## Gate evidence

| Gate item | Result | Evidence |
|---|---|---|
| §17 step 3: correct DB state, 409 on an unavailable player or court, no partial match rows | PASS | End-to-end smoke test implement.md, §17 checklist (2026-11-30), line 5: E2E stale confirm 409 with the board unchanged; `MatchConfirmIT` 409 cases with row counts |
| Suggestions do not persist; confirm persists exactly one planned match | PASS | End-to-end smoke test implement.md, §17 checklist (2026-11-30), line 4 |
| Court and player cannot be assigned twice; finish / cancel releases both | PASS | End-to-end smoke test implement.md, §17 checklist (2026-11-30), line 5: `MatchLifecycleIT` |
| Second round accounts for waiting; host can always override | PASS | End-to-end smoke test implement.md, §17 checklist (2026-11-30), line 7 |

## Notes and retro
