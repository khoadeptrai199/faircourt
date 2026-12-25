# F30 review — Game visibility

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` | 2026-12-22 (round 1) | working-tree diff of `feature/game-visibility` against the design and plan | 2 medium, 9 low findings (S1 to S11); all fixed or accepted, see below |
| `privacy-reviewer` | 2026-12-22 (round 1) | same diff | 3 low findings (P1 to P3); fixed or sent to backlog, see below |
| `scope-guardian` | 2026-12-25 (round 2) | same diff after the round 1 fixes | OK: no high or medium; 4 low (R2-S1…R2-S4), see below |
| `privacy-reviewer` | 2026-12-25 (round 2) | same diff | No issues at any severity |
| Owner | | | OPEN |

## Findings

Round 1 (2026-12-22). Fix IDs are the review item names (M1, M2, L1 to L6) in `implement.md` "Review fixes".

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| S1 | medium | `VisibilityControl.tsx`, `Button.tsx` | The pressed level button stacked `font-black` on `Button`'s `font-extrabold`; Tailwind orders same-property utilities by name, so `font-black` lost and the word was not bolder (design section 7 asks for a heavier border and bold, not colour alone) | M1: new `emphasized` prop on `Button` picks `font-black` + `border-4` instead of `font-extrabold` + `border-2`; `VisibilityControl` passes `emphasized={pressed}`. Other `Button` users keep the same classes | FIXED |
| S2 | medium | `GameVisibilityMigrationIT` | The `insertRow` helper always wrote `COALESCE(:visibility, 'LINK_ONLY')`, so the "insert without visibility stores LINK_ONLY" check never tested the column `DEFAULT` | M2: with a `null` level the helper leaves `visibility` out of the INSERT column list | FIXED |
| S3 | low | `GameVisibility` | `@JsonCreator` on the enum | Accepted by the owner's coordinator (2026-12-22), no change | ACCEPTED (reviewed, kept as built) |
| S4 | low | `copy/en.ts` | `visibility.confirmCancel` was the literal "Cancel" next to `hostBoard.cancel` | L1: both use one `cancelLabel` constant (same text); `visibilityCopy.test.ts` asserts `copy.hostBoard.cancel` and the text | FIXED |
| S5 | low | `VisibilityControl.tsx` | `border-4` after `border-2` relied on stylesheet order (same cause as S1) | M1 (same fix) | FIXED |
| S6 | low | `implement.md` "Files" | `features/match-review/lineup.test.ts` (fixture change forced by the type change) was not listed | L5: row added | FIXED |
| S7 | low | `API Document/frontend.md` | The host board row did not mention the three-level control or the confirm before "Everyone" | L5: clause added | FIXED |
| S8 | low | `.claude/flow/maps/api-routes.md`, feature `README.md` | Flow map footer still said the identity token is added on `HOST` routes only; "Open decisions" showed D-1 to D-7 as `PROPOSED` | L5: footer names the optional token on the game list and `GatewayRoute.tokenMode`; D-1 to D-7 show the Gate 1 approval of 2026-12-22 | FIXED |
| S9 | low | `PlaymatchServiceAccessIT`, `GatewayAccessMatrixIT` | Tests were weaker than the TC text: TC-11 checked only `visibility`; guest check-in accepted `200` or `201` | L4: TC-11 compares the whole game row before and after; check-in expects `201` (the code answers `201` for a new guest: `GuestController` `created ? CREATED : OK`) | FIXED |
| S10 | low | `GatewayRouteTable`, `CreateGameRequest`, `GameListingService`, `CreateGamePage.tsx` | Broken comment line ("signed-in" alone), Javadoc lines over 120 characters, the "pick a venue" hint not linked to the disabled radios | L6: comments rejoined, Javadoc wrapped, hint has id `cg-visibility-needs-venue` and the disabled radios list it in `aria-describedby` | FIXED |
| S11 | low | `implement.md` | T11 still `TODO` | T11 set `DONE`: `git merge-base --is-ancestor main HEAD` is true, `main` is `14139e2` (checked 2026-12-22) | FIXED |
| P1 | low | `GatewayRoutes.modeOf` | The optional identity token was inferred ("public route with an audience") | L2: `GatewayRoute.tokenMode` is a declared field; `OPTIONAL` only on the public games list, and the constructor refuses it unless the route is forwarded, public, `GET` only and has an audience; a forwarded host route must be `REQUIRED`; `modeOf` removed. `IdentityTokenModeTest` keeps "exactly one OPTIONAL route" on the explicit field and tests the refusals. No behaviour change | FIXED |
| P2 | low | `GatewayAccessMatrixIT` | `Cache-Control: no-store` on the list answer was not asserted | L3: asserted as exactly `no-store` for the anonymous and the signed-in caller (TC-30) | FIXED |
| P3 | low | identity token | No clock-skew allowance when services run on more than one host | Existing backlog item L-01 (already a pre-deployment gate) | BACKLOGGED (L-01) |

Round 2 (2026-12-25).

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| R2-S1 | low | `CLAUDE.md` | A new owner-decision paragraph (2026-12-22, Game visibility design approved) was added; the owner did not ask for a `CLAUDE.md` edit by name | Left in the working tree for the owner to keep or drop at commit | OPEN (owner) |
| R2-S2 | low | `GatewayRouteTable` | A comment line still broke after "OPTIONAL" | Comment rejoined | FIXED |
| R2-S3 | low | `CreateGamePage.tsx` | Comment cited "Game list with filters, design section 7" | Now cites "Game visibility, design section 7" | FIXED |
| R2-S4 | low | `Button.tsx` | The shared `Button` got an `emphasized` prop; other buttons keep the same classes, but this was only checked in the built CSS | Secondary button look on the host board and Create game seen in screenshots 2026-12-25 (unchanged); owner glance at TC-43 | OPEN (owner, T12) |

Privacy round 2: traced anonymous and guest-cookie-only callers (see only Everyone), the optional token (forged `X-Internal-*` headers stripped; token bound to audience, method, path), the listing PATCH (host-only, 409 on a closed game, audit line without personal data), response allowlists, V4 and database roles. Accepted residue: a token replayed within its 30 s life only widens the list to Signed-in players games. Possible extra tests (not required): guest-cookie-only list with a Signed-in players game present; a revoked session gets no token.

Status: `OPEN` | `FIXED` | `ACCEPTED (owner, reason)` | `BACKLOGGED`.

Left alone on purpose (named by the coordinator): clock skew (L-01); `@JsonCreator` on `GameVisibility`; `MatchFormat` and attendance enum number handling (separate backlog item).

## Acceptance trace

See "Acceptance evidence" in `implement.md` (one row per AC and layer). Open: TC-43 owner visual check.

## Gate

- Pre-commit pipeline: `scripts/precommit.sh` PASS 2026-12-25 (`PIPELINE OK`, run on the final code, Windows PC, WSL Ubuntu); details in `implement.md` "Commands executed"
- README / `API Document` updated: yes (L5)
- Result: rounds 1 and 2 done, no open high or medium finding; status `IN_REVIEW`; waits for the owner (TC-43 visual look, `CLAUDE.md` line, commit)
- Not verified: macOS arm64; owner's own visual check (TC-43); the pressed-button look is weak on the dark host-board card at 320 px (as designed, flagged to the owner)
