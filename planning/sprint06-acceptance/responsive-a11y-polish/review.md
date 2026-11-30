# F16 review — Responsive + accessibility polish

## Reviewers

| Reviewer | Date | Scope | Verdict |
|---|---|---|---|
| `flow-reviewer` (fresh session) | 2026-11-30 | `git diff feature/e2e-smoke-test` + untracked files | MINOR_REWORK, 85/100; all override gates PASS or N/A |
| `scope-guardian` | 2026-11-30 | same | 1 high (refresh kept data on 401/404), lows; no new copy, component, dependency, route or backend change |
| `privacy-reviewer` | 2026-11-30 | same | 2 medium (same refresh issue: host board and My game kept data after access ended), 1 low |
| Owner | — | — | browser checks TC-03…TC-05 pending |

One review round; the findings were fixed afterwards and checked by the pipeline (Vitest 56) and the E2E smoke (12/12), not by a second review.

## Findings

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | high / medium | `hooks/useAsync.ts` `afterRefreshFailure` | A failed refresh kept the data for every error: after 401/403 the host board stayed on screen; on My game the expired / not-joined view never came | 401/403/404 now replace the page; data kept only for network/5xx; 2 new tests | `FIXED` |
| 2 | low | `HostBoardPage` | Focus target stayed set after a failed change and moved focus later | Cleared on error | `FIXED` |
| 3 | low | `MyGamePage` | Polling continued after the feedback answer said 401; inline callback | Polling off once expired; `useCallback` | `FIXED` |
| 4 | low | `HomePage` | Login redirect without `next` | `next=/` | `FIXED` |
| 5 | medium | `implement.md` | Tasks, commands, evidence, deviations stale | Filled | `FIXED` |
| 6 | low | `HostBoardPage` focus fallback | Finds the list by its label text and sets `tabIndex` on a React heading by DOM | Kept (PlayerList not in the plan); owner keyboard check TC-04 | `ACCEPTED` |
| 7 | low | `useAsync` `refreshError: unknown` | `null` means "no error" | Kept | `ACCEPTED` |
| 8 | low | review ring `ink/15`, level pill `ink/20` | Below 3:1 | Owner chose fix: `ink/55` | `FIXED` |

## Gate

- Pre-commit pipeline: `PASS` (2026-11-30, WSL, final tree; Vitest 56)
- E2E smoke: `PASS` 12/12
- Result: `PASSED` for the code; AC-01, AC-03, AC-04 wait for the owner's browser checks
