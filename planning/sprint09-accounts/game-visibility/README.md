# F30 — Game visibility

| Field | Value |
|---|---|
| Sprint | S09 Accounts (added by the owner 2026-12-22: "start the find a game feature design") |
| Status | `IN_REVIEW` |
| Blueprint | §1 and §2 (discovery is outside the MVP; added by the owner's roadmap order of 2026-12-10), §3, §7, §11, §13, §15, §16 |
| Depends on | F22 (Game list with filters), F23 (Game map), F29 (Public signup), F08 (Create game), F06 (Host board) |
| Waiting for | Owner: visual look TC-43 (T12), keep or drop the CLAUDE.md line, commit |
| Suggested branch | `feature/game-visibility` |
| Last updated | 2026-12-25 |

Docs: [design.md](design.md) · [implement.md](implement.md) (task list; test cases at Gate 2) · review.md (added
when the review starts)

## Goal

Find a game (the game list and the game map) shows a game only to the people its host chose: a host picks one of three
levels for each game, "Link only", "Signed-in players" or "Everyone". A visitor who is not signed in sees only the games
marked "Everyone", plus a hint to sign in to see more; a signed-in player also sees the games marked "Signed-in
players". The game link `/g/:publicCode` and guest check-in keep working for everyone, whatever the level.

This is step 5 of the order the owner approved on 2026-12-10 (ROADMAP §4.1); the backlog item is L-30. It needed public
signup (F29) first, otherwise only seeded accounts could see the signed-in games.

## Scope

- In: a visibility level per game with three values (OD-33 a); "Everyone" is never the default (OD-33). Which of the
  other two is the default for a new game is for the design to settle: OD-35 calls "Signed-in players" "the new
  default", while F22 made listing opt-in ("Show in Discovery" off by default); the choice on Create game and a way for the host to change it on the host board (today's
  "Show in Discovery" switch, F22 D-3, becomes the three-level choice); the list and map routes answer by caller kind
  (anonymous: "Everyone" games only, OD-34 a; signed-in account: "Everyone" + "Signed-in players"); a sign-in hint for
  visitors who are not signed in; a migration that turns every game listed today into "Signed-in players" (OD-35 a);
  access-matrix and allowlist tests per caller kind.
- Out: Sign in with Google (L-34); a cap on listed games per account or any abuse control on listing (OD-41 left it to
  this feature to revisit: the design says whether it is needed now); host name or slots left on the cards (L-23); home
  "games near you" (L-21); hosts adding venues; Legal readiness wording (L-35).

## Acceptance criteria (draft until the design is APPROVED; sharpened by the design 2026-12-22)

Level names: "Link only" = `LINK_ONLY`, "Signed-in players" = `SIGNED_IN`, "Everyone" = `EVERYONE`. "Not signed in"
includes a visitor who holds only a guest cookie (if the owner accepts the recommendation for OD-48).

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | A visitor who is not signed in gets from `GET /api/v1/public/games` (list and map) only open "Everyone" games (all Game list filters, the 100 cap and `more` still apply), and sees the line "Sign in to see more games." whose link returns to the same page with its filters after sign-in | IT + HTTP + visual |
| AC-02 | A signed-in account gets open "Everyone" and "Signed-in players" games, never "Link only" games (its own included); the caller kind comes only from the identity token the gateway adds for a signed-in account | IT + `GatewayAccessMatrixIT` |
| AC-03 | A new game starts at the default level the owner chooses (recommended "Link only", OD-47); "Signed-in players" and "Everyone" need a venue from the list (400 otherwise) | IT |
| AC-04 | Only the game's own host can change its level, in any direction, while the game is open: another account 403, anonymous and guest-only 401, closed game 409 with the row unchanged | `AccessMatrixIT` (gateway + service) + IT |
| AC-05 | Every game listed before this feature is "Signed-in players" after the migration; unlisted games are "Link only" | migration IT |
| AC-06 | The game link `/g/:publicCode` and guest check-in work for a game at any level | IT |
| AC-07 | The list answer holds no field beyond the Game list allowlist for anonymous and signed-in callers alike, and no "Signed-in players" or "Link only" game reaches an anonymous caller through the list, the map or the venue route | `JsonAllowlist` + IT |
| AC-08 | The host picks the level on Create game (three radio options, "Link only" preselected) and on the host board (three buttons, confirm before "Everyone"); every option is text (not colour alone), ≥ 44 px, works by keyboard from 320 px | Vitest + browser check |

## Design notes

See [design.md](design.md). playmatch owns the level (column `game.visibility`, replaces `listed`). Today the gateway
forwards **no** identity token on public routes (read in `IdentityTokenFilter`); the design adds an optional token on
the list route only, so the list query filters by caller kind in the service, never in the browser (§16).

## Open decisions

| ID | Question | Status |
|---|---|---|
| OD-33 | Who may see a game in Find a game | DECIDED 2026-12-10: three-level choice, Public off by default |
| OD-34 | What a visitor who is not signed in sees | DECIDED 2026-12-10: (a) Public games only plus a sign-in line; exact copy approved in this design |
| OD-35 | Games already listed before the flag | DECIDED 2026-12-10: (a) become "Signed-in players" |
| OD-47 | Level of a new game ("Link only" or "Signed-in players"); OD-35's text and the Game list decision disagree | DECIDED 2026-12-22: "Link only" |
| OD-48 | What a visitor with only a guest cookie sees in Find a game | DECIDED 2026-12-22: same as not signed in |
| OD-49 | Listing abuse control now | DECIDED 2026-12-22: none now, revisit at the production launch gate |
| D-1…D-7 | Design decisions of this feature (data model, how the list learns the caller, response shape, host controls, route, hint) | DECIDED 2026-12-22: approved at Gate 1 (all recommendations), see design section 10 |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-22 | Feature created from L-30 (roadmap step 5) and placed in S09 Accounts at the owner's request ("start the find a game feature design"). Status `BACKLOG` | Owner, conversation 2026-12-22 |
| 2026-12-22 | Design started (`BACKLOG → DESIGN`); design.md and the implement.md task list drafted; ACs sharpened (AC-08 added for the host controls); OD-47…OD-49 proposed in ROADMAP §5. Status `WAITING_APPROVAL` (Gate 1) | Claude (design-architect), on the caller's request |
| 2026-12-22 | Gate 1 (spec) approved by the owner: D-1…D-7 as recommended; OD-47 (a) a new game starts at "Link only"; OD-48 (a) a visitor with only a guest cookie sees the same as someone not signed in; OD-49 (a) no listing abuse control now, revisit at the production launch gate (L-36); consent to drop the old `listed` column and its index in the new migration after copying its values (listed → Signed-in players, unlisted → Link only); the identity token is forwarded on the game list route for signed-in callers only; one response record for both callers; the copy table in design.md. Status `WAITING_APPROVAL → APPROVED` | Owner, conversation 2026-12-22 ("Approve all") |
| 2026-12-22 | Gate 2 (plan) approved by the owner: tasks T01–T12 and test cases TC-01…TC-44 in `implement.md` (TC-13 and TC-18 unused). Also approved: one local demo game may be set to `CLOSED` by a direct database update for the browser check of the disabled level buttons (local stack only; id recorded, set back afterwards); an old Create game body that still sends `listed` is accepted and creates a "Link only" game (unknown fields are ignored, as elsewhere in the API). Status `APPROVED → IN_PROGRESS` | Owner, conversation 2026-12-22 ("Approve, start build") |
| 2026-12-22 | Build loop finished: T01–T11 `DONE`; fresh-session review round 1 (scope-guardian, privacy-reviewer on Opus): 0 high, 2 medium, 12 low, all fixed except two accepted or backlogged (review.md). Backend verify and E2E (12 tests) PASS, run offline because Maven Central answers 429 from this network; the local stack runs the new gateway and playmatch jars copied into the containers (images not rebuilt), V4 applied to the local database; live API and 30 browser checks PASS. `scripts/precommit.sh` as written not run (its rebuild steps need Maven Central); each of its steps was run separately. T12 (visual check) is the owner's. Status `IN_PROGRESS → IN_REVIEW` (Gate 3) | Claude, conversation 2026-12-22 |
| 2026-12-25 | Gate 3 work: `scripts/precommit.sh` PASS (`PIPELINE OK`, twice, second run after two comment fixes); review round 2 (scope-guardian: no high or medium, 4 low; privacy-reviewer: no issues); stack rebuilt from source; browser and layout re-check PASS. Status stays `IN_REVIEW`; owner: TC-43 look, `CLAUDE.md` line, commit | Claude, owner request "Gate 3 … làm đi" 2026-12-25 |
