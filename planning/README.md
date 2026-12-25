# FairCourt planning board

The one place to create features, track their status, and read each feature's design and implementation plan.

- Spec: [FairCourt_Project_Blueprint.md](../FairCourt_Project_Blueprint.md). Precedence: §0 → Part II (§11–17) → Part I. The blueprint wins over anything in this folder.
- Plan: [ROADMAP.md](ROADMAP.md) (sprints, research, open decisions, later backlog)
- System design: [architecture/system-design.md](architecture/system-design.md) · Decision log: [architecture/decisions.md](architecture/decisions.md)
- Rules for agents: [.claude/rules/planning-workflow.md](../.claude/rules/planning-workflow.md), [.claude/rules/conventions.md](../.claude/rules/conventions.md)

Last updated: 2026-12-22

## Sprints

| Sprint | Goal | Gate | Status |
|---|---|---|---|
| [S00 Foundation](sprint00-foundation/SPRINT.md) | Docker stack, V1 schema, seed, pure matcher | §17 step 1 | DONE |
| [S01 Services + public read](sprint01-public-read/SPRINT.md) | Split into gateway + services (one schema each), shared API foundation, game rename, public game page | All services healthy; anonymous sees only public data through the gateway | DONE |
| [S02 Identity](sprint02-identity/SPRINT.md) | Account login, guest check-in, own attendance | §17 step 2 gate | DONE |
| [S03 Host board](sprint03-host-board/SPRINT.md) | Host board, approve/rest/leave, create game | Host sees full board; other account 403 | DONE |
| [S04 Match loop](sprint04-match-loop/SPRINT.md) | Suggest, swap, confirm, start, finish, cancel | §17 step 3 gate | DONE |
| [S05 Player loop](sprint05-player-loop/SPRINT.md) | My game, polling, feedback, host assessment | §17 step 4 gate | DONE |
| [S06 Acceptance](sprint06-acceptance/SPRINT.md) | E2E smoke, responsive/a11y polish, CI | §0 demo + §17 checklist | DONE |
| [S07 Discovery](sprint07-discovery/SPRINT.md) | Find games without a link: list with filters, then map (post-MVP, owner 2026-12-01) | feature ACs + only host-listed games, public fields only | DONE (reopened 2026-12-10 for F26, closed again 2026-12-10) |
| [S08 Deployment readiness](sprint08-hardening/SPRINT.md) | Hardened responses, rate limits, audit trail, supply-chain checks in CI, one database user per service; then a staging server in Vietnam | each feature's ACs + the pre-deployment checklist (L-01, L-31) met or explicitly still open | ACTIVE (sprint confirmed by the owner 2026-12-10) |
| [S09 Accounts](sprint09-accounts/SPRINT.md) | A person creates their own account (email + emailed code), then finds games for signed-in players; later Sign in with Google (roadmap steps 4–6) | each feature's ACs + blueprint §15 signup rollout gate | ACTIVE (sprint chosen by the owner 2026-12-14) |

## Features

| ID | Feature | Sprint | Status | Depends on | Waiting for | Docs |
|---|---|---|---|---|---|---|
| F00 | Walking skeleton | S00 | DONE | — | — | [README](sprint00-foundation/walking-skeleton/README.md) |
| F18 | Service split skeleton (gateway + auth/player/playmatch services, schema per service) | S01 | DONE | F00 | — | [README](sprint01-public-read/service-split/README.md) · [design](sprint01-public-read/service-split/design.md) · [implement](sprint01-public-read/service-split/implement.md) |
| F01 | API foundation: shared error lib, gateway route table, request ID, CSRF bootstrap, test harness | S01 | DONE | F18 | — | [README](sprint01-public-read/api-foundation/README.md) · [design](sprint01-public-read/api-foundation/design.md) · [implement](sprint01-public-read/api-foundation/implement.md) |
| F19 | Game rename ("session" → "game": tables, routes, names, copy) | S01 | DONE | F18, F01 | — | [README](sprint01-public-read/game-rename/README.md) · [design](sprint01-public-read/game-rename/design.md) · [implement](sprint01-public-read/game-rename/implement.md) |
| F02 | Public game page (+ format, minimum sets, price) + frontend foundation | S01 | DONE | F01, F19 | — | [README](sprint01-public-read/public-game-page/README.md) · [design](sprint01-public-read/public-game-page/design.md) · [implement](sprint01-public-read/public-game-page/implement.md) |
| F20 | Look and feel ("Court lines"): own visual identity for home + public game page | S01 | DONE | F02 | — | [README](sprint01-public-read/look-and-feel/README.md) · [design](sprint01-public-read/look-and-feel/design.md) |
| F03 | Account login, logout, `GET /me` | S02 | DONE | F01 | — | [README](sprint02-identity/account-login/README.md) |
| F21 | Password reset (forgot password, OTP by email) | S02 | DONE | F03 | — | [README](sprint02-identity/password-reset/README.md) · [design](sprint02-identity/password-reset/design.md) |
| F04 | Guest check-in + guest cookie | S02 | DONE | F02 | — | [README](sprint02-identity/guest-check-in/README.md) |
| F05 | Own attendance status + member join | S02 | DONE | F03, F04 | — | [README](sprint02-identity/my-attendance-status/README.md) · [design](sprint02-identity/my-attendance-status/design.md) |
| F06 | Host board | S03 | DONE | F03 | — | [README](sprint03-host-board/host-board/README.md) · [design](sprint03-host-board/host-board/design.md) · [implement](sprint03-host-board/host-board/implement.md) · [review](sprint03-host-board/host-board/review.md) |
| F07 | Attendance management (approve, left) | S03 | DONE | F06 | — | [README](sprint03-host-board/attendance-management/README.md) · [design](sprint03-host-board/attendance-management/design.md) · [implement](sprint03-host-board/attendance-management/implement.md) · [review](sprint03-host-board/attendance-management/review.md) |
| F08 | Create game | S03 | DONE | F03 | — | [README](sprint03-host-board/create-game/README.md) · [design](sprint03-host-board/create-game/design.md) · [implement](sprint03-host-board/create-game/implement.md) · [review](sprint03-host-board/create-game/review.md) |
| F09 | Match suggestions (read-only) | S04 | DONE | F07 | — | [README](sprint04-match-loop/match-suggestions/README.md) · [design](sprint04-match-loop/match-suggestions/design.md) · [implement](sprint04-match-loop/match-suggestions/implement.md) |
| F10 | Match confirm + tap-to-swap review | S04 | DONE | F09 | — | [README](sprint04-match-loop/match-confirm/README.md) · [design](sprint04-match-loop/match-confirm/design.md) · [implement](sprint04-match-loop/match-confirm/implement.md) · [review](sprint04-match-loop/match-confirm/review.md) |
| F11 | Match start / finish / cancel | S04 | DONE | F10 | — | [README](sprint04-match-loop/match-lifecycle/README.md) · [design](sprint04-match-loop/match-lifecycle/design.md) · [implement](sprint04-match-loop/match-lifecycle/implement.md) · [review](sprint04-match-loop/match-lifecycle/review.md) |
| F12 | My game: own assignment + polling | S05 | DONE | F05, F11 | — | [README](sprint05-player-loop/my-match-assignment/README.md) · [design](sprint05-player-loop/my-match-assignment/design.md) · [implement](sprint05-player-loop/my-match-assignment/implement.md) · [review](sprint05-player-loop/my-match-assignment/review.md) |
| F13 | Match-fit feedback | S05 | DONE | F12 | — | [README](sprint05-player-loop/match-feedback/README.md) · [design](sprint05-player-loop/match-feedback/design.md) · [implement](sprint05-player-loop/match-feedback/implement.md) · [review](sprint05-player-loop/match-feedback/review.md) |
| F14 | Host skill assessment | S05 | DONE | F06 | — | [README](sprint05-player-loop/host-assessment/README.md) · [design](sprint05-player-loop/host-assessment/design.md) · [implement](sprint05-player-loop/host-assessment/implement.md) · [review](sprint05-player-loop/host-assessment/review.md) |
| F15 | End-to-end smoke test + acceptance check | S06 | DONE | F13 | — | [README](sprint06-acceptance/e2e-smoke-test/README.md) · [design](sprint06-acceptance/e2e-smoke-test/design.md) · [implement](sprint06-acceptance/e2e-smoke-test/implement.md) · [review](sprint06-acceptance/e2e-smoke-test/review.md) |
| F16 | Responsive + accessibility polish | S06 | DONE | F12 | — | [README](sprint06-acceptance/responsive-a11y-polish/README.md) · [design](sprint06-acceptance/responsive-a11y-polish/design.md) · [implement](sprint06-acceptance/responsive-a11y-polish/implement.md) · [review](sprint06-acceptance/responsive-a11y-polish/review.md) |
| F17 | CI pipeline | S06 | DONE | F01 | — | [README](sprint06-acceptance/ci-pipeline/README.md) · [design](sprint06-acceptance/ci-pipeline/design.md) · [implement](sprint06-acceptance/ci-pipeline/implement.md) |
| F22 | Game list with filters | S07 | DONE | F03, F06, F08 | — | [README](sprint07-discovery/game-list/README.md) · [design](sprint07-discovery/game-list/design.md) · [implement](sprint07-discovery/game-list/implement.md) · [review](sprint07-discovery/game-list/review.md) |
| F23 | Game map | S07 | DONE | F22 | — | [README](sprint07-discovery/game-map/README.md) · [design](sprint07-discovery/game-map/design.md) · [implement](sprint07-discovery/game-map/implement.md) · [review](sprint07-discovery/game-map/review.md) |
| F24 | CI dependency cache | S06 | DONE | F17 | — | [README](sprint06-acceptance/ci-dependency-cache/README.md) · [design](sprint06-acceptance/ci-dependency-cache/design.md) · [implement](sprint06-acceptance/ci-dependency-cache/implement.md) · [review](sprint06-acceptance/ci-dependency-cache/review.md) |
| F25 | Long title overflow | S06 | DONE | F08, F16 | — | [README](sprint06-acceptance/long-title-overflow/README.md) · [design](sprint06-acceptance/long-title-overflow/design.md) · [implement](sprint06-acceptance/long-title-overflow/implement.md) · [review](sprint06-acceptance/long-title-overflow/review.md) |
| F26 | Game link box ("Got a game link?" paste box on the home page, L-29) | S07 | DONE | F02, F20 | — | [README](sprint07-discovery/game-link-box/README.md) · [design](sprint07-discovery/game-link-box/design.md) · [implement](sprint07-discovery/game-link-box/implement.md) · [review](sprint07-discovery/game-link-box/review.md) |
| F27 | Security baseline (headers, rate limits, audit log, CI scanning, one DB user per service; L-31) | S08 | DONE | F03, F06, F07, F17 | — | [README](sprint08-hardening/security-baseline/README.md) · [design](sprint08-hardening/security-baseline/design.md) · [implement](sprint08-hardening/security-baseline/implement.md) · [review](sprint08-hardening/security-baseline/review.md) |
| F28 | Staging deployment (VPS in Vietnam, Caddy + HTTPS, GHCR + SSH deploy, backups; L-32) | S08 | IN_PROGRESS | F27, F17, F24 | Owner: buy the server (no domain), runbook steps 1–9 | [README](sprint08-hardening/staging-deployment/README.md) · [design](sprint08-hardening/staging-deployment/design.md) · [implement](sprint08-hardening/staging-deployment/implement.md) |
| F29 | Public signup (email + emailed code, consent record; L-33) | S09 | DONE | F03, F21, F27 | — (merged as PR #46; AC-08 visual check still open) | [README](sprint09-accounts/public-signup/README.md) · [design](sprint09-accounts/public-signup/design.md) · [implement](sprint09-accounts/public-signup/implement.md) |
| F30 | Game visibility (Find a game per level: Link only / Signed-in players / Everyone; L-30) | S09 | IN_REVIEW | F22, F23, F29, F08, F06 | Owner: visual look TC-43, CLAUDE.md line, commit | [README](sprint09-accounts/game-visibility/README.md) · [design](sprint09-accounts/game-visibility/design.md) · [implement](sprint09-accounts/game-visibility/implement.md) |

Open decisions (OD-xx) are listed with options and a recommendation in [ROADMAP.md §5](ROADMAP.md#5-open-decisions).

## How this folder works

### Layout

```text
planning/
  README.md                 this board (update it whenever a status changes)
  ROADMAP.md                sprint plan, research, open decisions, later backlog
  architecture/
    system-design.md        system design and pattern catalog
    decisions.md            architecture decision log (AD-xx)
  _templates/               copy these when creating a sprint or feature
  sprintNN-<name>/
    SPRINT.md               sprint goal, gate, feature list, demo, retro
    <feature-name>/         one folder per feature (plain name, no ID)
      README.md             status card: goal, scope, acceptance criteria, decisions
      design.md             technical design (written in phase DESIGN)
      implement.md          tasks, files, commands run, evidence per AC (phase IN_PROGRESS)
      review.md             reviewer findings and gate result (phase IN_REVIEW)
```

A feature folder starts with `README.md` only; `design.md`, `implement.md` and `review.md` are added when that phase starts. Feature IDs (`F01`, `F02`, …) are unique across all sprints and never reused. Acceptance criteria are numbered per feature (`AC-01`) and referenced from elsewhere as `F04/AC-02`.

### Status values

| Status | Meaning | Who moves it |
|---|---|---|
| `BACKLOG` | Folder + README with goal, scope, draft acceptance criteria | Claude or owner |
| `DESIGN` | `design.md` is being written | Claude |
| `WAITING_APPROVAL` | Design complete; open decisions listed for the owner | Claude |
| `APPROVED` | Owner approved the design (date recorded in the decision log) | **Owner only** |
| `IN_PROGRESS` | Tasks in `implement.md` are being done | Claude |
| `IN_REVIEW` | All tasks done with evidence; `scope-guardian` + `privacy-reviewer` run; `review.md` filled | Claude |
| `CHANGES_REQUESTED` | Review found issues; goes back to `IN_PROGRESS` | Claude |
| `DONE` | Review passed, pre-commit pipeline green, docs synced, owner committed | Owner confirms |
| `BLOCKED` | Waiting for a named decision or prerequisite | Anyone |

### Definition of Ready (before `IN_PROGRESS`)

- Design `APPROVED` by the owner; every blocking OD for this feature is decided.
- Plan and test cases in `implement.md` approved by the owner (Gate 2, owner decision 2026-11-18).
- Dependencies are `DONE`, or the owner explicitly allowed starting earlier.
- All new user-facing copy in the design's copy table is approved.
- No new dependency, config file or route outside the blueprint without an approval entry in the decision log.

### Definition of Done

- Every acceptance criterion has `PASS` evidence from an actually executed command or check, or an owner-accepted `NOT VERIFIED` note.
- Tests added per [conventions](../.claude/rules/conventions.md): unit tests for rules, PostgreSQL integration tests, `AccessMatrixIT` rows for every new route, JSON allowlist assertions for every non-host response.
- Pre-commit pipeline green (`docs/guides/WSL_GITHUB_WORKFLOW.md` §10 on the Windows machine; same steps on the Mac).
- `scope-guardian` and `privacy-reviewer` report no open high/medium findings.
- `API Document/*.md` and the feature's `implement.md` reflect the delivered behavior (`README.md` stays empty by owner request 2026-11-17); this board, the sprint file and the feature README show the new status.

### Creating or advancing a feature

Use the `/feature` skill:

- `/feature new S03 waitlist-chip — short intent` creates the `waitlist-chip/` folder (plain name, next free ID inside the files) from the templates, status `BACKLOG`, and adds it to this board and the sprint file.
- `/feature F04` runs exactly one next phase for F04 (design → stop for approval; approved → implement; implemented → review) and updates all status places.
- `/feature board` checks that this board, the sprint files and the feature READMEs agree.
