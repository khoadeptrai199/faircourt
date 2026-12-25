# FairCourt discovery map — modules, data, tests

Built 2026-11-18 by reading the code on branch `feature/agentic-workflow` (based on `feature/guest-check-in`). Refresh when a service, schema, migration or test class is added (`/flow` docs step).

## Backend modules (`backend/pom.xml`)

| Module | Package | Owns | Migrations (`src/main/resources/db/migration/`) | Tests |
|---|---|---|---|---|
| `libs/common-web` | `com.faircourt.common…` | error model (`ErrorCode`), request ID, identity token, test support (`@IntegrationTest`, `TestDatabase`) | — | `ErrorCodeTest`, `RequestIdFilterTest`, `TestSupportTest`, `IdentityTokenTest`, `CallerIdentityArgumentResolverTest` (identity token v2 in `com.faircourt.common.identity`, bound to service, method and path, 2026-11-26) |
| `libs/matching` | `com.faircourt.matching` | pure matcher: `MatchSuggester`, `BoardSnapshot`, `Proposal`, `ReasonCode` (`SIMILAR_LEVEL`, `BALANCED_TEAMS`, `LONG_WAIT`), `Warning` (`WIDE_SKILL_GAP`, `UNKNOWN_LEVEL`), `SuggestionResult.NoSuggestionReason` (`WAITING_FOR_PLAYERS`, `NO_FREE_COURT`) | — | `MatchSuggesterTest`; golden cases: [../golden/matcher-cases.md](../golden/matcher-cases.md) |
| `services/gateway` | `com.faircourt.gateway` (`account`, `common`, `csrf`, `guest`, `player`, `routing`, `security`) | route table `routing/GatewayRouteTable`, account session (`fc_sid`), CSRF, login throttle, header sanitizer | — | `GatewayAccessMatrixIT`, `AccountLoginIT`, `GuestCheckInIT`, `CsrfBootstrapIT`, `HostRoutesIT`, `MyFeedbackIT`, `FeedbackRatingDownIT`, `DownstreamErrorIT`, `AuthServiceDownIT`, `GatewayHealthIT`, `HeaderSanitizerIT`, `RequestIdIT`, `AbsoluteSessionTimeoutFilterTest`, `LoginThrottleTest`, `GameListIdentityIT`, `IdentityTokenModeTest` |
| `services/auth-service` | `com.faircourt.auth` (`account`, `guest`, `passwordreset`, `security`, `common`) | schema `auth`: `app_user`, `guest_access`, `password_reset` | `V1__initial_schema`, `V2__rename_session_to_game`, `V3__password_reset` | `AccountVerifyIT`, `GuestCredentialIT`, `PasswordResetIT`, `PasswordRulesTest`, `AuthSchemaIT`, `AuthServiceAccessIT`, `SchemaBoundaryTest` |
| `services/player-service` | `com.faircourt.player` (`assessment`, `common`, `guest`, `level`, `member`, `security`, `seed`) | schema `player`: `player_profile`, `skill_assessment` | `V1__initial_schema`, `V2__rename_session_to_game` | `PlayerSchemaIT`, `HostAssessmentIT` (assessment), `GuestProfileIT`, `PlayerLevelsIT`, `GuestAnswersTest`, `PlayerServiceAccessIT`, `SchemaBoundaryTest` |
| `services/playmatch-service` | `com.faircourt.playmatch` (`access`, `assessment`, `attendance`, `board`, `common`, `discovery`, `game`, `guest`, `match`, `player`, `security`, `seed`, `venue`) | schema `playmatch`: `game`, `attendance`, `play_match`, `match_player`, `venue` | `V1__initial_schema`, `V4__game_visibility`, `V3__venue_and_listing`, `V2__rename_session_to_game` | `PublicGameIT`, `GuestCheckInIT`, `HostBoardIT`, `HostGamesIT`, `HostAttendanceIT`, `AttendanceStateTest`, `CreateGameIT`, `GameServiceTest`, `PlaymatchSchemaIT`, `PlaymatchServiceAccessIT`, `SchemaBoundaryTest`, `MatchSuggestionsIT`, `MatchConfirmIT`, `MatchLineupTest`, `MatchLifecycleIT`, `MatchStateTest`, `MyAssignmentIT`, `MatchParticipantIT`, `HostAssessmentIT`, `GameVisibilityMigrationIT`, `GameVisibilityTest`, `GameListingIT`, `PublicGameListIT` |
| `services/rating-service` | `com.faircourt.rating` (`common`, `feedback`, `playmatch`, `security`) | schema `rating`: `match_feedback` (Match-fit feedback, 2026-11-30) | `V1__match_feedback` | `FeedbackIT`, `PlaymatchDownIT`, `RatingSchemaIT`, `RatingServiceAccessIT`, `SchemaBoundaryTest` |
| `tests/e2e-smoke` | `com.faircourt.e2e` | no main code; end-to-end smoke test against the running stack (End-to-end smoke test, 2026-11-30) | — | `HostGuestFlowE2E` (only with `-Pe2e`: `docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify`, stack up) |

Next free migration number: auth `V4`, player `V3`, playmatch `V5` (V4 `game_visibility`, Game visibility 2026-12-22; V3 `venue_and_listing`), rating `V2`.

## Compose services (`compose.yaml`)

`postgres`, `gateway` (host 9090), `auth-service`, `mailpit`, `player-service`, `playmatch-service` (JDWP 9092), `rating-service` (no host port), `frontend` (host 9091), `backend-test` (profile `test`), `backend-format` (profile `tools`).

## Frontend (`frontend/src`)

| Folder | Contents |
|---|---|
| `api/` | `client.ts` (only `fetch` caller), `errors.ts`, `types.ts`, `account.ts`, `games.ts`, `host.ts`, `passwordReset.ts` |
| `features/` | `create-game/`, `home/`, `host-board/`, `join/`, `login/`, `my-game/`, `password-reset/`, `public-game/` |
| `routes/` | route table: `/`, `/g/:publicCode`, `/g/:publicCode/join`, `/my/games/:gameId`, `/host/games/new`, `/host/games/:gameId`, `/games` (Find a game, 2026-12-01; `?view=map` = Game map 2026-12-02), `/login`, `/forgot-password`, `/reset-password`, `*` |
| `components/`, `hooks/`, `lib/`, `copy/en.ts`, `styles/` | shared UI, `useAsync`/`useMutation`, helpers, all copy, tokens |

Frontend unit tests: Vitest 5.1.0 (`npm test` = `vitest run`, no config file, finds `src/**/*.test.ts`; first test `features/match-review/lineup.test.ts`, Match confirm 2026-11-26; `features/my-game/myCard.test.ts`, My game 2026-11-27; `features/my-game/feedback.test.ts`, Match-fit feedback 2026-11-30; `features/host-board/assess.test.ts`, Host skill assessment 2026-11-30). Hooks: `useAsync` (`reload`, `refresh` without loading), `useMutation`, `usePolling` (My game 2026-11-27), `useAccount`.

Map (Game map 2026-12-02): `leaflet` 1.9.4 (+ dev `@types/leaflet` 1.9.23), imported only by `features/discovery/GameMap.tsx`, which `FindGamePage` loads lazily (own chunk). OpenStreetMap standard tiles; tile images use `referrerPolicy: strict-origin-when-cross-origin`; the app keeps `<meta name="referrer" content="no-referrer">`. Zoom buttons enlarged to 44px in `styles/globals.css`.

## Validators

`scripts/precommit.sh` (full pipeline; frontend step runs `format:check`, `npm test`, `build` since Match confirm), fast commands in `.claude/flow/config.json`.

CI (CI pipeline, 2026-12-01): `.github/workflows/ci.yml` runs on push to `main` and on every pull request, on `ubuntu-24.04`, with the same Docker Compose commands as the pipeline: `backend` (`backend-test`: `mvn -B clean verify`), `frontend` (`format:check`, `npm test`, `build`), `guards` (no `.env` / `.idea/` tracked; no applied migration changed: against the PR base, or on a push to `main` against the commit before the push). Check only, no secrets, no deploy; E2E smoke is not in CI.
