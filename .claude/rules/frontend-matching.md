---
paths:
  - "frontend/**"
  - "backend/**/matching/**"
---

# Frontend and matching engine (blueprint §5, §6, §14, §16)

## Part A — Frontend (§6, §7, §16)

Stack: React + TypeScript + Vite, Tailwind CSS with explicit tokens and a small in-house component set (§7). Pinned (owner-approved 2026-11-09): Node 24.22.2, React 19.3.1, Vite 8.3.7, Tailwind 4.3.5 (tokens live in `src/styles/tokens.css` as a Tailwind v4 `@theme`), TypeScript 7.0.2. Exact versions in `package.json`; lockfile is generated inside the Node container. New packages need owner approval. Approved and added 2026-11-18: `react-router` 8.5.1 (OD-01), `@fontsource/inter` 5.3.0 (Look and feel D-1).

### Structure (§16)

```text
frontend/src/
  api/          client.ts, types.ts, games.ts, matches.ts
  components/   Button.tsx, StatusBadge.tsx, CourtCard.tsx, EmptyState.tsx
  features/     public-game/, join/, my-game/, host-board/, match-review/
  routes/       route definitions and access guards
  styles/       tokens.css, globals.css
```

- API DTO types in `src/api/types.ts`. One small fetch wrapper handles credentials, CSRF, typed errors, loading.
- Route-specific state stays in each page. No global state library (§16).

### Routes (§16)

| Route | Data | Empty/error states |
|---|---|---|
| `/g/:publicCode` | public summary | unknown code → friendly 404; closed → read-only |
| `/g/:publicCode/join` | public summary + guest POST | in-place validation; pending-approval panel after submit |
| `/my/games/:gameId` | own `/me` only | pending, ready/no match, assigned, playing, finished/closed, expired guest access |
| `/host/games/:gameId` | host board | no ready players, fewer than one full match (4 doubles / 2 singles, OD-20), occupied courts, request failure |
| `/host/games/:gameId/review` | suggestion preview | wide gap warning, stale 409, Cancel/Confirm |

- Player page polls its own endpoint every 15 s while visible + explicit Refresh button. No WebSocket (§16).
- Swap = tap one player then another; works with keyboard; no drag-and-drop required (§16).

### Components (§16)

`GameHero`, `QuestionStep`, `StatusBadge`, `CourtCard`, `PlayerChip` (host only), `WaitIndicator` (host only), `MatchProposal`, `SwapSelector`, `MyAssignmentCard`, `EmptyState`, `ErrorBanner`, `ConfirmDialog`.

### Design tokens (§6, §16)

| Token | Value |
|---|---|
| Background | `#F7F8F4` |
| Surface | `#FFFFFF` |
| Text | `#10202A` |
| Action (court green) | `#157B63` |
| Pale highlight (mint) | `#DDF7E8` |
| Accent (shuttle yellow) — not small body text, not sole carrier of meaning | `#F9C94D` |
| Error | `#B64243` |

Typography: Inter or system sans; 16px body, 14px supporting, 20px card title, 28px page title. 8px spacing grid; card padding 16px phone / 24px desktop; radius 12–16px. Max width 1200px host, 720px player. Buttons ≥ 44px high. Under 768px: one column + compact bottom nav; 768px+: wider court/ready layouts. Must work from 320px width (§17).

Accessibility: text label + color for every status; visible keyboard focus; check real color contrast against WCAG 2.2 — do not assume a pair passes.

Contrast rules (measured 2026-11-30, test `frontend/src/styles/contrast.test.ts`): `text-accent` only on `bg-action` and only at >= 24px regular / >= 18.66px bold (3.33:1 passes only as large text); never on light backgrounds (accent on surface is 1.56:1). Input and choice borders use `border-ink/55` (>= 3:1 non-text contrast), not a lighter opacity.

### Page states and copy (§6, §16)

- Every fetch: `loading / success / empty / error`. Every host mutation: `idle / saving / success / conflict`. Disable buttons while saving.
- `409` → "This lineup changed. Refresh suggestions" (keep the rest of the host's state).
- `403` → "You don't manage this game" + link to public page.
- Guest cookie expired → "Check in again and tell the host to remove your old entry."
- Guest join success → "Waiting for host approval".
- Other copy examples from §6: "You're in", "Your next match: Court 2", "This match may have a wide skill gap." Do not invent new user-facing copy without approval.

## Part B — Matching engine (§5, §14)

- Pure function, e.g. `List<Proposal> suggest(BoardSnapshot snapshot)`. No repository access, no mutation, no Spring. Lives in the library `backend/libs/matching/` (package `com.faircourt.matching`) and is called only by `playmatch-service` (AD-11, AD-18).
- `BoardSnapshot`: ready attendance IDs, private bands (nullable), `availableSince`, `matchesPlayed`, last three partners per player, free court numbers.
- Suggestions write nothing; only host confirm persists (§11).

### Deterministic v1 policy (§14)

> **Pending owner-approved changes.** The steps below are the blueprint's doubles-only policy, and they are what the code implements today. Two owner decisions will change it: **OD-20** (a game is `SINGLES` = 2 players per match, or `DOUBLES` = 4) and **OD-19 (b)** (the matcher also favours players below the game's `min_sets`; shown as progress, e.g. "3/6"). The exact new rules are **not written yet**: AD-19 (team size from the snapshot) is still PROPOSED, and no selection order for `min_sets` has been decided. Design both in F09 and get the owner's approval before changing `MatchSuggester`. Until then, do not change the matcher.

1. Pool = up to 24 `READY` players not in an unfinished match; only free courts.
2. `slots = 4 × min(freeCourts, floor(readyCount / 4))`.
3. Select: sort by `matchesPlayed ASC`, `availableSince ASC`, attendance UUID; take first `slots`.
4. Group: sort selected by effective band 1…4, then same tie-breakers. `null` band = 2 **for calculation only** + `UNKNOWN_LEVEL` warning.
5. Consecutive groups of four → free courts in court-number order.
6. For each four, test the 3 unique team splits; rank by `teamGap = |sum(A) − sum(B)|`, then repeat-partner count over each player's last three **finished** matches, then stable UUID order.
7. `spread = max − min` band; `spread ≥ 2` → `WIDE_SKILL_GAP`.
8. Fewer than four ready → `WAITING_FOR_PLAYERS`; no free court → `NO_FREE_COURT`.
9. Reason codes from rules only (e.g. `SIMILAR_LEVEL`, `BALANCED_TEAMS`, `LONG_WAIT`), never AI.

Court compatibility is scored before team balance (§5). This is intentionally a simple heuristic, not a global optimizer — do not "improve" it without owner approval.

### Required boundary tests (§14)

Four equal-band players · `[1,2,3,4]` warns about spread even when team sums tie · one unknown band · four zero-match players chosen before four one-match players · fewer than four ready · occupied court excluded · two simultaneous courts never reuse an attendance ID · same snapshot → same ordering. Assert policy and invariants, not internal implementation details.

When F09 adds singles and minimum sets, add the matching boundary tests (e.g. fewer than two ready in a singles game, a below-minimum player chosen first) as part of that approved design; all doubles tests above stay.
