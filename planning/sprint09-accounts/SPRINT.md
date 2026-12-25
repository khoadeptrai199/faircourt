# S09 — Accounts

| Field | Value |
|---|---|
| Status | `ACTIVE` |
| Goal | A person can create their own account with an email and an emailed code, then find games meant for signed-in players; later they can also sign in with Google (roadmap steps 4–6) |
| Gate | Not a blueprint §17 gate (the MVP gates are closed with S06). Gate = the acceptance criteria of each feature in this sprint; blueprint §15 rollout gate "before wider public signup, add account verification/recovery and abuse controls" met for signup |
| Blueprint | §3, §7, §11, §13, §15 (public signup is outside the MVP; added by the owner's roadmap order of 2026-12-10) |
| Started / finished | 2026-12-14 / — |

Sprint created 2026-12-14 for step 4 of the approved order in [ROADMAP.md §4.1](../ROADMAP.md) (L-33 Public signup). The owner chose a new sprint "S09 Accounts" for roadmap steps 4–6 (L-33, L-30, L-34) on 2026-12-14, while Staging deployment (S08) waits for the server purchase.

## Features

| ID | Feature | Status |
|---|---|---|
| F29 | [Public signup](public-signup/README.md) | `DONE` |
| F30 | [Game visibility](game-visibility/README.md) | `IN_REVIEW` |

## Demo at sprint end

1. <filled in when the designs are approved>

## Gate evidence

| Gate item | Result (`PASS` / `FAIL` / `NOT VERIFIED`) | Evidence |
|---|---|---|

## Notes and retro

- 2026-12-14 — Sprint created by the owner's choice (new sprint instead of widening S08). Later features (Find a game for signed-in players L-30, Sign in with Google L-34) are added here when they start, each with the owner's OK.
- 2026-12-22 — F30 Game visibility (L-30) added at the owner's request ("start the find a game feature design").
- 2026-12-22 — F30 design and task list drafted; `WAITING_APPROVAL` (Gate 1). Proposed OD-47…OD-49.
- 2026-12-22 — F30 Gate 1 (design) approved by the owner; OD-47…OD-49 decided as recommended. Status `APPROVED`.
- 2026-12-22 — F30 Gate 2 (plan and test cases) approved by the owner. Status `IN_PROGRESS`.
- 2026-12-22 — F30 build loop finished; `IN_REVIEW` (Gate 3). Stack images not rebuilt (Maven Central 429); new jars copied into the running containers.
