# F23 — Game map

| Field | Value |
|---|---|
| Sprint | S07 Discovery |
| Status | `BACKLOG` |
| Blueprint | §1 (out of the first release), §3, §13 |
| Depends on | F22 |
| Waiting for | F22 done; then design (map library and tile provider need owner approval) |
| Suggested branch | `feature/game-map` |
| Last updated | 2026-12-01 |

Docs: design.md · implement.md · review.md (added when each phase starts)

## Goal

A visitor sees the listed games of Ho Chi Minh City as points on a map and taps one to see its summary and open it (backlog L-14, L-22).

## Scope

- In: map view of the same public list as F22 (venue coordinates from F22); tap a point → summary card → public game page.
- Out: real-time court / people updates (needs Kafka / WebSocket, later), call or chat with the host (L-15, L-16), join request flow (L-24), animations (L-25).

## Acceptance criteria (draft)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Listed games appear as points at their venue; tapping one shows its public summary | visual |
| AC-02 | The map uses only the public list fields (no names, no players) | allowlist |

## Open decisions

| ID | Question | Status |
|---|---|---|
| — | Map library and tile provider (new npm package, external tile server) | to design |

## Decision log

- 2026-12-01 — Created as backlog in S07 (owner: list first, map next).
