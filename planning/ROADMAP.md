# FairCourt MVP roadmap

Status: PROPOSED (2026-11-17; sprint plan rewritten the same day for microservices, OD-17). Sprint content follows the blueprint §17 build order; open decisions below need the owner.
Progress (2026-12-07): sprints S00–S07 are `DONE` (board: [README.md](README.md)); only OD-12 is still open. 2026-12-10: next steps after S07 planned in section 4.1 (later backlog L-29…L-40, decisions OD-32…OD-39, all decided except OD-38 which waits for a lawyer). Section 1 is the 2026-11-17 snapshot and is kept as history.
Board: [README.md](README.md) · System design: [architecture/system-design.md](architecture/system-design.md)

## 1. Where the project is (repository scan, 2026-11-17)

| Area | What exists | What does not exist yet |
|---|---|---|
| Infra | `compose.yaml` (postgres 18.6, backend, frontend; `test` and `tools` profiles), opt-in `compose.backend-dev.yaml`, ports 9090–9093, pinned versions (README) | CI workflow |
| Database | `V1__initial_schema.sql` copied verbatim from §12 | No further migrations |
| Backend | `SecurityConfig` (health public, everything else `denyAll`, CSRF on), `ClockConfig`, `LocalDemoSeeder` (JdbcClient, idempotent, one transaction), `PublicCodeGenerator`, pure `matching/` package (`MatchSuggester`, `BoardSnapshot`, `Proposal`, `ReasonCode`, `Warning`, `SuggestionResult`) | No controllers, services, entities, repositories, error handling, login, guest access |
| Backend tests | `MatchSuggesterTest` (13 cases incl. all §14 boundary tests), `DatabaseSchemaIT` (seed idempotency, busy-court and unreleased-player indexes), context test | Authorization / API integration tests |
| Frontend | Vite + React 19 + Tailwind 4 tokens (`tokens.css` `@theme`), one `HomePage` at `/` | Router, API client, any §16 route, shared components |
| Docs | README (run/test/format/verification log), `API Document/backend.md` + `frontend.md` (status per route = "Not started") | — |

The README verification log shows slice 1 verified on the Mac (2026-11-09) and on Windows WSL (2026-11-12). Nothing was re-run for this roadmap.

## 2. Research: what similar products do

Sources are app-store listings, vendor help pages and marketing pages, so their claims are the vendors' and were not tested. Fetched 2026-11-17.

| Product | What it does that is relevant | Source |
|---|---|---|
| PaQueueKa (iOS) | Host creates a session; players join by a 6-character code or QR without an account; matches built by skill tier, recent partners mixed up, fewer rematches vs. same opponents; finished players go to the back of the queue; late joiners do not jump ahead; host or player can "sit out" without losing their place; queue sortable by "Longest wait", players waiting 20+ min are tagged; host can edit lineups mid-match and fix a skill tier; rotation modes (balanced, FIFO, challenger court); scores, rankings, fees, badges, tournaments in paid tiers | [App Store](https://apps.apple.com/jp/app/paqueueka-badminton-queue/id6770977347) |
| BRL – Badminton Ready List (iPad) | Players check in as "Ready for Game"; sorted by arrival time or break duration; tracks match counts "so everyone gets an equal chance"; suggests the next group | [App Store](https://apps.apple.com/us/app/-/id6608966866) |
| Badminqueue 2 (iPad) | Chooses next players per court, sorts by match count, can match by level and gender; v1.0.4 moved queue logic to a percentage basis and added an on-court timer (search summary; the listing page itself returned 404 when fetched) | [App Store](https://apps.apple.com/no/app/badminqueue-2/id6466697521) |
| Reclub | Clubs with host-run sessions, RSVP, join requests, placeholder "reserve" for players without the app; skill split by court is a club convention, ratings via DUPR integration for pickleball | [Help center](https://help.reclub.co/hc/reclub-help/en/categories/reclub), [FAQ](https://pickleball.reclub.co/faq), [Hosting tips](https://pickleball.reclub.co/blog/10-insider-secrets-to-hosting) |
| Playtomic | Starting level from a one-time questionnaire, explicitly "an estimate"; a reliability indicator (low/medium/high) that starts low; a level set in a certified club session starts at medium reliability | [Level system](https://playerhelp.playtomic.com/hc/en-gb/articles/43310980754193-How-the-Playtomic-level-system-works), [Reliability](https://intercom.help/getplaytomic/es/articles/8625153-the-level-reliability-variation) |
| Reclub community survey (Indonesia padel, 2026) | Reports that only 9% of respondents trust their own self-assessment as the single rating method (single regional sample) | [Survey](https://coolmeets.reclub.co/research/padel-ratings-indonesia-2026-results) |
| PB League (pickleball league) | Weighted pairing optimizer (session partners, sit-outs, sit-out variance, opponents, rank balance, ...); admin can rerun, regenerate part of a round, and edit any pairing manually before "lock & save" | [Feature page](https://pb-league.github.io/league/marketing.html) |
| Padel Americano/Mexicano apps | Americano = everyone partners everyone; Mexicano = standings drive pairings; at least one listing summary reports user complaints about repeated partners and unequal game counts | [Padelmix](https://mwm.ai/apps/padel-americano-padelmix/6505054587), [Americano Padel](https://apps.apple.com/app/id1536633475) |
| Open-source | Court-assignment prototype in Java (no skill balancing seen), a Docker+PostgreSQL badminton tournament planner, an open rating engine | [Badminton-Algorithm-java](https://github.com/Reinyerr/Badminton-Algorithm---java), [tournament planner](https://mfuglsang.github.io/badminton_tournament_planner/?lang=en), [OpenRating](https://badminton.openrating.app) |

### What this means for FairCourt

Already in the blueprint, and the research supports it (no change needed):

- Join by code without an account → guest check-in (§3, §12). A shared code alone is never identity in FairCourt (§3); PaQueueKa's listing does not say how it handles that.
- "Games played first, then waited longest" is what BRL, Badminqueue and PaQueueKa describe → §14 selection order.
- Visible waiting time → `WaitIndicator` (§6). The "tag after N minutes" threshold is not in the blueprint → OD-14.
- Avoid repeat partners → §14 split ranking.
- Human review before saving (PB League "lock & save", PaQueueKa edit lineup) → suggest → swap → confirm (§5, §13).
- A self-assessment is only a starting estimate (Playtomic; 9% trust figure) → provisional band + `SELF_REPORTED → OBSERVED → CONFIRMED` + host observation (§4, F14).

Gaps the research exposed in the blueprint (added as open decisions, not decided here):

- "Sit out without losing your place" vs. FairCourt's `READY ↔ RESTING`: the blueprint does not say whether `available_since` is kept or reset → OD-07.
- Rejecting a pending guest: the §11 state diagram has no `PENDING → LEFT` → OD-15.

Ideas kept for after the MVP pilot (see §6): QR code for the public link, repeat-opponent penalty, rotation modes, fixed pairs, self-service sit-out, offline-tolerant host actions, host-assisted check-in for people without a phone. Fees, rankings, badges, tournaments and mini games stay out (§3 "Explicitly later").

## 3. Planning principles

1. **Runnable vertical slices** (§8): every sprint ends with something demoable through the real UI or HTTP API, tests green, stack starting with `docker compose up --build -d`.
2. **Easy → hard, inside dependency order**: read-only before writes, anonymous before authenticated, single-row writes before multi-row transactions. The hardest feature (F10 confirm) comes after the plumbing it needs is proven.
3. **Foundation once, reuse everywhere**: F01/F02 build error handling, the security route table, the test harness, the API client and the async-state hooks. Later features add a route line, a DTO, a query or service, and test rows; they do not edit the plumbing.
4. **Additive change**: new behavior = new classes, new migration `V<n>`, new rows in `AccessMatrixIT`. Never widen one audience's DTO to serve another (§13).
5. **Privacy first**: each read endpoint selects only the columns its audience may see; tests check response keys against an allowlist (system-design §6, §12).
6. **Decisions before code**: anything the blueprint does not decide becomes an `OD-xx` and blocks only the feature that needs it.
7. **One service boundary at a time** (OD-17): a new service appears in the sprint that first needs it; a new internal route or event is listed in its feature design and approved first.
8. **Backend first, then that feature's frontend** (owner 2026-11-17), before the next feature starts.

## 4. Sprint plan

Timebox per sprint is the owner's call. Blueprint §8 estimates the whole MVP at 4–6 weeks of part-time evenings (an estimate, not a commitment). Difficulty is my estimate.

| Sprint | Features | Difficulty | Blueprint | Gate |
|---|---|---|---|---|
| S00 Foundation | F00 | — | §0, §12, §14, §17-1 | Deterministic two-court proposal, no duplicate players — **DONE** (built as one app; F18 splits it) |
| S01 Services + public read | **F18 Service split skeleton**, F01 API foundation (shared lib + gateway), F02 Public session page (+ price, format, minimum sets) | Hard (F18), Easy (F01, F02) | §0, §13, §16; OD-17…OD-20 | All services healthy with one command; anonymous sees only public data through the gateway; errors, request ID and CSRF bootstrap tested |
| S02 Identity | F03 Account login (gateway session + auth-service), F04 Guest check-in (first saga), F05 Own attendance + member join | Medium–Hard | §11, §12, §13, §15 | Guest sees only own state (§17-2); services accept identity only from the gateway |
| S03 Host board | F06 Host board (sets played vs. minimum), F07 Attendance management, F08 Create session (format, minimum sets, price) | Medium | §3, §6, §11, §13; OD-18…OD-20 | Host creates a session, approves a guest, sees the full board; another account gets 403 |
| S04 Match loop | F09 Suggestions (singles + doubles), F10 Confirm + swap, F11 Start/finish/cancel | Hard | §5, §11, §12, §14, §15; OD-20 | Correct DB state, 409 on unavailable player/court, no partial rows (§17-3) |
| S05 Player loop | F12 My game (own sets played), F13 Feedback in **rating-service**, F14 Host assessment in player-service | Medium | §4, §13, §16 | Assigned players see only their own match/court; others see none (§17-4) |
| S06 Acceptance | F15 E2E smoke through the gateway, F16 Responsive/a11y, F17 CI, F24 CI dependency cache (added 2026-12-02) | Medium | §0, §6, §16, §17-5 | All six §0 steps and the §17 checklist PASS with evidence |
| S07 Discovery (post-MVP, owner 2026-12-01) | F22 Game list with filters (L-18), F23 Game map (L-14) | Medium | owner direction; OD-27…OD-31 | Feature ACs; only host-listed games, public fields only |
| Later (not scheduled) | Notifications + Kafka, call/chat with host (L-15, L-16), storage (L-13), the rest of the later backlog (section 6 below) | — | owner direction | Needs owner decision per item |

Mapping to §17: step 1 = S00 (+ F18 re-proves it on the split services); step 2 = S01 + S02 + guest approval in F07; step 3 = S04; step 4 = S05; step 5 = S06 (local part). The order of the §17 gates is unchanged. Product additions from the owner (singles/doubles, price, minimum sets) are added to the features that already own those screens and rules, not as separate sprints.

```mermaid
flowchart LR
    F00["F00 skeleton"] --> F18["F18 service split"]
    F18 --> F01["F01 API foundation"]
    F01 --> F02["F02 public page"]
    F01 --> F03["F03 login"]
    F02 --> F04["F04 guest check-in"]
    F03 --> F05["F05 own attendance"]
    F04 --> F05
    F03 --> F06["F06 host board"]
    F03 --> F08["F08 create session"]
    F06 --> F07["F07 attendance mgmt"]
    F07 --> F09["F09 suggestions"]
    F09 --> F10["F10 confirm + swap"]
    F10 --> F11["F11 start/finish/cancel"]
    F05 --> F12["F12 my game"]
    F11 --> F12
    F12 --> F13["F13 feedback"]
    F06 --> F14["F14 host assessment"]
    F13 --> F15["F15 E2E smoke"]
    F12 --> F16["F16 polish"]
    F01 --> F17["F17 CI"]
```

F14 (host assessment) and F17 (CI) have few dependencies and can be pulled earlier if a sprint has room.

### 4.1 Next after S07 (owner approved the order 2026-12-10)

Each step becomes a feature when it starts and goes through the three gates as usual. Step 1 is done (F26 Game link box). Step 2 started on 2026-12-10: sprint [S08 Deployment readiness](sprint08-hardening/SPRINT.md) with feature F27 [Security baseline](sprint08-hardening/security-baseline/README.md). The owner approved Gate 1 (design, D-1…D-7) and Gate 2 (plan and test cases) on 2026-12-10, and confirmed the sprint name and the placement of the feature in it. F27 is `DONE` (2026-12-11, PR #36). Step 3 started on 2026-12-11: feature F28 [Staging deployment](sprint08-hardening/staging-deployment/README.md) in S08; the owner approved Gate 1 (design, D-1…D-12) on 2026-12-11. Step 4 started on 2026-12-14 while Staging deployment waits for the server purchase: new sprint [S09 Accounts](sprint09-accounts/SPRINT.md) (owner choice, holds steps 4–6) with feature F29 [Public signup](sprint09-accounts/public-signup/README.md); consent mechanism built now with placeholder wording, final wording in L-35 (owner 2026-12-14). The owner approved Gate 1 (design, D-1…D-10, OD-40…OD-46) on 2026-12-15.

| Order | Later backlog item | Why in this place |
|---|---|---|
| 1 | L-29 "Got a game link?" paste box | Small, depends on nothing |
| 2 | L-31 Security baseline | Gate before any deployment |
| 3 | L-32 Staging deployment (VPS in Vietnam, OD-32) | Learn deployment early, fake demo data only |
| 4 | L-33 Public signup (email + emailed OTP) | Needed by steps 5 and 6 |
| 5 | L-30 Find a game needs an account unless the game is Public | Needs signup |
| 6 | L-34 Sign in with Google | Extends signup |
| 7 | L-35 Legal readiness | Gate before a public launch |
| 8 | L-36 Production launch + domain | After steps 2, 4 and 7 |
| 9 | L-37 Two UX modes, one tap on court | Real users to test with |
| 10 | L-38 Phone-number OTP | Needs OD-37 and OD-38 |
| 11 | L-39 Kafka + notifications + performance | Goes with push notifications |
| 12 | L-40 User guides | When the UX is stable |

Research behind steps 2, 3, 7 and 8: local report "Bảo mật và triển khai FairCourt" (2026-12-10, `docs/reports/`, local-only and not in git, on the Windows machine). It is research, not legal advice; items marked UNVERIFIED there stay unverified.

## 5. Open decisions

Each decision blocks only the features listed. "Recommended" is a proposal; nothing here is decided until the owner says so and it is logged in the feature's decision log (and in `CLAUDE.md` if project-wide).

| ID | Question | Options | Recommended | Blocks |
|---|---|---|---|---|
| OD-01 | Frontend routing for the §16 routes | (a) add `react-router` (exact version checked on npm at implementation time) · (b) small in-house router on `history.pushState` | **DECIDED 2026-11-18: (a)** `react-router`, basic declarative use only (`<Routes>`/`<Route>`/`<Link>`). Latest on npm checked 2026-11-18: 8.5.1 (published 2026-10-27; peer `react >=19.2.7`, engine `node >=22.22.0`); pin exact version when added | F02 |
| OD-02 | How does the browser learn `sessionId` for `/my/sessions/:sessionId`, `GET /sessions/{id}/me` and `POST /sessions/{id}/join`? §13's public response forbids "names or match IDs" and the guest-join example body has no `sessionId` | (a) add `sessionId` to the public summary · (b) only return it from guest/member join · (c) key player routes by `publicCode` (changes §16 routes) | (a): an opaque UUID grants nothing because every private route checks identity; members need it before joining, so (b) alone is not enough | **DECIDED 2026-11-18: (a)** the public summary returns the opaque internal id (named per OD-22) | F02, F04, F05 |
| OD-03 | Login screen route and where a host lands after login (§16 names no login route) | (a) `/login?next=…`, back to `next` or home · (b) login dialog on the home page | **DECIDED 2026-11-18: (a)**, approved with Account login design D-1 (`/login?next=…`, back to `next` or home) | F03 |
| OD-04 | How a host reaches `/host/sessions/:id`. §13 has no "my sessions" route | (a) new `GET /api/v1/host/sessions` (sessions hosted by the caller) · (b) public page shows a Manage link when the caller is the host (adds a field to the public DTO) · (c) URL only from seed log / bookmark | **DECIDED 2026-11-25: (a)** `GET /api/v1/host/games` + "Games you host" on the home page (owner) | F06 |
| OD-05 | Create-session UI: §3 step 1 and §13 `POST /sessions` exist, but §6/§16 have no screen | (a) API + tests only in MVP · (b) small form at `/host/sessions/new` | **DECIDED 2026-11-26: (b)** form at `/host/games/new`, reached from "Games you host" (owner) | F08 |
| OD-06 | Guest cookie lifetime: "expire it shortly after the session" (§12) | `ends_at` + N hours (N = ?) | **DECIDED 2026-11-18: `ends_at` + 12 h**, approved with Guest check-in design D-1 | F04 |
| OD-07 | `available_since` rules the blueprint leaves open: on `RESTING → READY`, on guest approval `PENDING → READY`, and on cancel | keep the earlier value vs. reset to now, per transition | Approval: keep join time. Resting → ready: keep (PaQueueKa-style "sit out without losing your place"). Cancel: keep (the players did not play). **Approval part DECIDED 2026-11-26: keep** (owner); resting part moot (no Rest button, F07); **cancel part DECIDED 2026-11-27: keep** (owner, Match start / finish / cancel design D-1) | F07, F11 |
| OD-08 | Frontend/browser test tooling | (a) none in MVP; HTTP-level smoke test in Java (no new dependency) · (b) add Vitest for pure UI logic (swap reducer) · (c) add Playwright for a phone-viewport browser test (§7 mentions one) | **DECIDED 2026-11-26: (b) for F10** (owner, Match confirm design D-6): Vitest dev dependency for the swap reducer; **2026-11-30 (owner, smoke test design D-2): (c) Playwright not taken now**, HTTP-level smoke test + manual 375 px / desktop check | F10, F15 |
| OD-09 | CI: add a GitHub Actions workflow (§7, §17 say CI runs backend tests and frontend build) | approve file + scope | **DECIDED 2026-11-30 (owner, CI design): approved** — tests + build + guards, no deploy, same Compose commands as local | F17 |
| OD-10 | Closing a session (`OPEN → CLOSED`): §11 defines closed behavior, §13 has no route | (a) out of MVP; only seed/DB sets CLOSED, services still enforce read-only · (b) add a host route | **DECIDED 2026-11-26: (a)** out of MVP (owner, Create game design) | F02, F08–F11 |
| OD-11 | May the host also play in their own session? Seed host has no player profile | (a) no in MVP · (b) yes, host joins as member | **DECIDED 2026-11-18: (b)** the owner chose yes, the host joins as a member (differs from the recommendation (a)); the host then needs a player profile (the seed host has none), settled in the Own attendance status design | F05, F06 |
| OD-12 | Version label: title says v0.4, Part II says v0.3 (existing open question in `CLAUDE.md`) | — | — | none |
| OD-13 | What the public page's `Join session` button does before guest check-in (F04) ships | (a) visible but disabled with "Coming soon" (same pattern as the home page's Host login) · (b) hidden until F04 | **DECIDED 2026-11-18: (a)**, owner: visible and disabled | F02 |
| OD-14 | Wait indicator on the host board: minutes only, or a highlight after N minutes? | minutes only · highlight after N | **DECIDED 2026-11-25: minutes only** (owner) | F06 |
| OD-15 | Can the host reject a pending guest (`PENDING → LEFT`)? Not in the §11 diagram | allow · do not allow | **DECIDED 2026-11-26: allow** (owner), so a mistaken or duplicate check-in can be cleared | F07 |
| OD-16 | How does a player learn the `matchId` that `POST /sessions/{id}/me/feedback` requires? `/me` lists `matchNo`, `courtNo`, `matchState` only | (a) add own `matchId` to the `/me` assignment · (b) feedback body uses `matchNo` instead | **DECIDED 2026-11-30 (owner, Match-fit feedback design D-1): body keeps `matchId` (§13); the player learns it from `/me` `feedbackDue: {matchId, matchNo, courtNo}`** (own last finished, unanswered match). Earlier (2026-11-27): not in the `/me` assignment | F13 |
| OD-17 | Architecture style: one Spring app (blueprint) vs. microservices | (A) modular monolith · (B) microservices from the MVP · (C) monolith now, microservices later | **DECIDED 2026-11-17: (B)**, owner choice, learn-by-doing pet project; overrides the blueprint's "one deployable application" and "microservices later". Service split, Kafka timing and data ownership still to be designed and approved (system-design rewrite). Owner answers 2026-11-17: `player-service` OK; Kafka later (when notifications/events are needed), not in S01; one PostgreSQL container; one repo with one folder per service; backend first, then the frontend of that feature. Further owner answers 2026-11-17: core service is named **`playmatch-service`** (play session, attendance, matches, matcher library); feedback goes to a separate **`rating-service`**, built in S05; one schema per service but **one shared DB user** (boundaries kept by convention and tests, not by DB grants) | all features, S00 rework |
| OD-18 | Price for the whole play session (shown? split per person? who collects?) | (a) later backlog · (b) MVP: price shown on the session page only · (c) MVP: price + per-person share | **DECIDED 2026-11-17: (b), revised the same day:** the session shows a **price per person by gender as a range** (demo: men 75,000–85,000 VND, women 65,000–75,000 VND). Shown only; players pay the host directly, outside the app; payment is later. Price is optional when the host posts the session | `playmatch-service`, public page |
| OD-19 | Minimum games committed per player per session (usually 6): what does it change? | (a) display target + progress only · (b) the matcher also favours players below the minimum · (c) later backlog | **DECIDED 2026-11-17: (b), shown as progress.** 1 set = one game to 21 points = one match in the app; after a set the player rests. Host board shows each player's sets played vs. the minimum ("3/6") and which court/set they are on; a player sees how many sets they have played. Minimum is set per play session by the host when posting it (default 6, editable, allowed 1–20) | matcher, host board, my-game |
| OD-20 | Singles or doubles: the owner says it depends on how the court is set up for walk-in players. The blueprint MVP is doubles only (4 players per match) | (a) doubles only in MVP, singles later · (b) MVP: each session (or each court) is singles or doubles | **DECIDED 2026-11-17: (b)** each play session is either singles (2 players per match) or doubles (4 players per match), chosen by the host | `playmatch-service`, matcher, host board |
| OD-21 | Who is the "host" in the app: the group organizer (blueprint) or the venue owner? Owner described the venue owner managing courts and walk-in players | (a) one role "host" = whoever creates the session; may be a venue owner or an organizer · (b) separate venue-owner role | **DECIDED 2026-11-17:** the host is the person who **rents** the courts and recruits walk-in players for that play session; not the owner of the venue. One host role per session, as in the blueprint. A venue-owner role, if ever needed, comes with `venue-service` later | auth, `playmatch-service` |
| OD-22 | Word for the play event ("buổi chơi"): the owner does not want "session" in API URLs, class names, tables or copy | meetup · event (clashes with future Kafka events) · game (clashes with "game to 21") · play | **DECIDED 2026-11-18: game.** "Game" = one play event a host posts. A single contest to 21 points is a **match** in code and a **set** in UI copy; "game" is never used for it again. "Session" stays only for the technical login/HTTP session. Implemented 2026-11-18 as F19 Game rename (Flyway V2 in playmatch/auth/player, routes `/public/games/...` and `/g/:publicCode`, naming table in `conventions.md` "Domain words") | all features |
| OD-23 | Can the host mark a resting player as left (`RESTING → LEFT`)? §11 draws only `READY → LEFT` | allow · do not allow (Back to ready, then Mark as left) | **MOOT 2026-11-26**: owner chose no Rest button in F07, so no row reaches `RESTING` | F07 |
| OD-24 | Can the host undo "left" (`LEFT → READY`)? Not in the §11 diagram | (a) no, left is final in MVP · (b) allow | **DECIDED 2026-11-26: (a)** left is final (owner) | F07 |
| OD-25 | Owner: players do not use the app during play; "host puts players on a court → Playing, host taps Done when the set ends". Drop the blueprint's `ASSIGNED` step (planned match on a court card, then Start)? | (a) keep §11 `ASSIGNED → PLAYING` · (b) confirming a match makes players `PLAYING` at once | **DECIDED 2026-11-26: (a) keep `ASSIGNED`** (owner, Match confirm design D-1): §0 steps 3–4 need `PLANNED` + host Start; Start sits on the board court card | F10, F11 |
| OD-26 | Which start/end times may a host pick when creating a game? Blueprint only has `ends_at > starts_at` | (a) only end after start · (b) also the game has not ended yet and lasts at most 12 hours · (c) (b) plus start at most 60 days ahead | **DECIDED 2026-11-26: (b)** the game has not ended yet and lasts at most 12 hours (owner) | F08 |
| OD-27 | Source of the real venue rows for Discovery (name, address, area, coordinates); Claude must not invent venues | (a) owner sends 5–15 venues with coordinates from Google Maps · (b) a few clearly fake demo venues at owner-picked points, real list later · (c) hosts add venues (needs moderation) | **DECIDED 2026-12-01: (a) + (b)** (owner) | F22 |
| OD-28 | What is an "area" in the Discovery filter? (Vietnam removed the district level in 2025, as far as known — not verified) | (a) familiar old district names · (b) new official ward names · (c) both | **DECIDED 2026-12-01: (a)** (owner) | F22 |
| OD-29 | Can the host turn "Show in Discovery" off / on after creating a game? | (a) yes, switch on the host board while open · (b) only at creation | **DECIDED 2026-12-01: (a)** (owner) | F22 |
| OD-30 | Map library for the Discovery map (new npm package) | (a) Leaflet 1.9.4 used directly · (b) Leaflet + react-leaflet 5.0.0 (Hippocratic licence) · (c) MapLibre GL 6.20.0 · (d) no street map | **DECIDED 2026-12-02: (a)** Leaflet 1.9.4 used directly (owner) | F23 |
| OD-31 | Map tile provider (the tile server sees the visitor's IP and viewed area) | (a) OpenStreetMap standard tiles, light use, attribution · (b) commercial free tier with API key · (c) own tiles | **DECIDED 2026-12-02: (a)** for local / pilot; move to (b) or (c) before a public launch (pre-deployment gate) (owner) | F23 |
| OD-32 | Where do the staging and production servers run? Research 2026-12-10: under the Personal Data Protection Law 91/2025/QH15 (Art. 20) and Decree 356/2025 (Art. 17), keeping Vietnamese users' data on a foreign server counts as a cross-border transfer (impact dossier, Form 09, within 60 days, no small-business relief); four of eight international cables were down from 2026-08-25 | (a) a VPS in Vietnam · (b) a VPS in Singapore · (c) Singapore for staging with fake demo data only, Vietnam for production | **DECIDED 2026-12-10: (a)** server in Vietnam (owner). Provider and plan are chosen in the staging design (L-32). **2026-12-11 (owner, Staging deployment D-1):** staging on VinaHost Cheap-SSD4 (4 GB, KVM, monthly); production provider decided with L-36 | L-32, L-36 |
| OD-33 | Who may see a game in Find a game (list and map)? Owner 2026-12-10: Find a game needs an account, except games the host marks **Public** | (a) one choice with three levels: "Link only" / "Signed-in players" / "Everyone" · (b) two switches: "Show in Discovery" plus "Public" (Public only when Discovery is on) | **DECIDED 2026-12-10:** a Public flag exists and is **off by default**; shown as **(a)** one choice with three levels (owner approved the recommendation) | L-30 |
| OD-34 | What does a visitor who is not signed in see on Find a game? | (a) only Public games, plus a line "Sign in to see more games" · (b) the whole page needs sign-in | **DECIDED 2026-12-10: (a)** (owner approved the recommendation; the exact copy is approved in the feature design) | L-30 |
| OD-35 | Games already shown in Discovery before the Public flag exists | (a) they become "Signed-in players" (same as the new default) · (b) they keep showing to everyone (become Public) | **DECIDED 2026-12-10: (a)** (owner approved the recommendation), matches the default-off decision in OD-33 | L-30 |
| OD-36 | How is "Sign in with Google" built? | (a) Spring Security OAuth2 Client in the gateway · (b) Keycloak (L-17) | **DECIDED 2026-12-10: (a)** in the gateway (owner approved the recommendation) | L-34 |
| OD-37 | Channel for a phone-number OTP | (a) SMS brandname through a Vietnamese provider (needs carrier registration, probably a legal entity — not verified) · (b) Zalo ZNS (needs a verified Zalo Official Account and approved templates) · (c) Firebase Phone Auth (about USD 0.15 per SMS to Vietnam, partly verified 2026-12-10) · (d) later | **DECIDED 2026-12-10: (d) later** (owner approved the recommendation): choose the channel after the legal form (OD-38) is clear; NIST SP 800-63B Rev 4 lists SMS as a "restricted" authenticator | L-38 |
| OD-38 | Legal form of the operator before a public launch | (a) stay an individual · (b) register a household business · (c) company | Open until a lawyer has answered (owner approved 2026-12-10: ask a lawyer first; questions in the local research report, see L-35). Law 91/2025 already applies to individuals; its small-business relief (Art. 38) does not name unregistered individuals (not verified) | L-35, L-36, L-38 |
| OD-39 | One database user per service instead of one shared user (changes OD-17 / AD-12) | (a) one role per service with rights on its own schema only, plus a separate migration role · (b) keep one shared user | **DECIDED 2026-12-10: (a)** before the public launch (owner approved the recommendation): a broken-into service then cannot read other schemas. Revises the "one shared DB user" part of OD-17 / AD-12; AD-12 is updated in the Security baseline design | L-31 |
| OD-40 | What does the player profile of a self-signed-up account hold, and who sets the first level? Blueprint silent: §11 regulars are "pilot-provisioned"; today a member profile is created at the first join with no level and a name taken from the email before `@` (My attendance D-1) | (a) display name only, asked at signup; no level until a host sets it with Host skill assessment (as members today) · (b) display name plus the four self-check questions at signup (provisional level, as guests; changes the internal member-profile contract) · (c) nothing at signup; profile at first join, named after the email before `@` (today's behaviour; shows part of a stranger's email to hosts) | **DECIDED 2026-12-15: (a)** (owner, Public signup Gate 1): least personal data, no new internal contract, and the host already judges members' levels on court | F29 |
| OD-41 | Can a self-signed-up account host games straight away? §11: "Any signed-in account may create a session; the creator is its sole host" — written for pilot-provisioned accounts | (a) yes, §11 unchanged · (b) only accounts the owner marks as hosts (new column and an admin step) · (c) yes, with a cap on open games per account | **DECIDED 2026-12-15: (a)** (owner, Public signup Gate 1): §11 unchanged; games are link-only unless the host lists them, and Find a game (L-30) can revisit listing abuse | F29 |
| OD-42 | How does a self-signed-up account enter a game it joins? §11: "Regulars enter as `READY`; guests enter as `PENDING` and the host approves them" — with public signup anyone can become a "regular" and skip the approval guests get | (a) `READY` at once (§11 as written) · (b) every member join starts `PENDING` except the game's own host; the host approves with the existing Approve button · (c) only self-signed-up accounts start `PENDING` (needs an account-origin marker passed to playmatch-service) | **DECIDED 2026-12-15: (b)** (owner, Public signup Gate 1): one rule for every non-host member, no new data; a deliberate deviation from §11 "Regulars enter as READY", which the owner accepted also for seeded members who join through the app (seeded attendance rows written by the seeder stay `READY`). Built in Public signup | F29 (member join, F05) |
| OD-43 | Minimum age at signup. Research notes (secondary sources, not verified) mention consent of a child aged 7+ and the legal representative only for publishing a child's private-life information; no general signup age was found | (a) no age question now; signup stays switched off on every server until Legal readiness (L-35) decides · (b) a required "I am N or older" box now, N chosen by the owner · (c) ask the date of birth | **DECIDED 2026-12-15: (a)** (owner, Public signup Gate 1): no age question; signup stays off on every server until Legal readiness (L-35) decides. No unverified legal copy, no extra personal data. Not legal advice | F29, L-35 |
| OD-44 | Is signup turned on and off by a setting? Staging has no mail and holds fake data only (Staging deployment D-9) | (a) yes: a setting, on only in the local profile and off by default elsewhere; off → both signup routes answer 404 and the page says signup is not open · (b) no setting; on staging codes simply never arrive | **DECIDED 2026-12-15: (a)** (owner, Public signup Gate 1): `faircourt.signup.enabled`, on only in the local profile; off → both routes 404. Safe default on every server; production turns it on explicitly at the launch (L-36) | F29 |
| OD-45 | Which consent purposes does signup record (Law 91/2025 Art. 9: separate consent per purpose, per research notes, not verified)? | (a) one combined consent · (b) two required purposes: account (email for sign-in, codes and security mails) and play (name and the host-recorded level shown to hosts of joined games) · (c) (b) plus an optional purpose for future notice mails | **DECIDED 2026-12-15: (b)** (owner, Public signup Gate 1): two required boxes, one per real use of the data; no box for mails that do not exist yet. Wording stays a placeholder for the lawyer (L-35). Not legal advice | F29, L-35 |
| OD-46 | Password minimum length. The owner asked for "NIST SP 800-63B Rev 4" (sec. 3.1.1.2: at least 15 characters for a password used alone, per the research notes) and "reuse the Password reset rules" (at least 12); the two differ | (a) keep 12 for signup and reset · (b) 15 for every new password (signup and reset), keep the 72-byte BCrypt cap (refused, never cut) · (c) 15 and lift the 72-byte cap by pre-hashing (changes the password encoder) | **DECIDED 2026-12-15: (b)** (owner, Public signup Gate 1): minimum 15 for every new password (signup and password reset), 72-byte cap kept; existing passwords keep working. Gap that stays: NIST "SHOULD allow at least 64 characters" is not met for long non-ASCII passwords because of the 72-byte cap | F29 (and Password reset rules) |

## 6. Later backlog (not scheduled)

Nothing here enters a sprint without an owner decision. IDs are stable.

| ID | Idea | Origin |
|---|---|---|
| L-01 | Private pilot deployment + one real session (§8 milestone 4, §17 step 5). Gate before it: HTTPS with `COOKIE_SECURE=true`, `__Host-` cookie names, real SMTP, and (owner 2026-11-26, Host board review) a random `INTERNAL_TOKEN_SECRET` instead of the public `.env.example` value, plus 1–2 s clock-skew allowance in the identity token check if services run on more than one host | Blueprint  **Added 2026-12-10 (Security baseline review):** the demo seed must be off and the demo password changed before any deployment — the global failed-login budget spares an address that logged in successfully in the last 24 h, so anyone holding the public demo account would be exempt from it. |
| L-02 | Installable PWA; offline-tolerant host actions | Blueprint §7, PaQueueKa |
| L-03 | Vietnamese UI copy | Blueprint §6 |
| L-04 | QR code for the public session link | PaQueueKa |
| L-05 | Repeat-opponent penalty in the matcher | PaQueueKa, PB League |
| L-06 | Rotation modes (FIFO, challenger court) as alternative policies | PaQueueKa |
| L-07 | Fixed pairs that always play together | PaQueueKa "bonded pairs", blueprint §5 "manual pairings" |
| L-08 | Player self-service sit-out | PaQueueKa |
| L-09 | Host-assisted check-in for people without a phone | Blueprint §3 "Can assist", Reclub "reserve" |
| L-10 | Close-session route (if OD-10 = later) | Blueprint §11 |
| L-11 | Account verification and abuse controls before public signup (recovery by emailed code moved into the MVP as F21, owner 2026-11-18) | Blueprint §15 |
| L-12 | Modules 2–4: recurring sessions/RSVP, live tournament, swing review | Blueprint §2 |
| L-13 | `storage-service` (files: avatars, videos, …): build when the first feature needs file storage | Owner 2026-11-17 |
| L-14 | Discovery map (Ho Chi Minh City first): venues with open play sessions as points on a map, like Google Maps; tapping one shows a summary (group name, price, minimum sets, level, time); real-time updates of courts/people | Owner 2026-11-17 (future direction; reason Kafka is expected) ; scheduled as F23 Game map in S07 (2026-12-01) |
| L-15 | Show the **host's** phone number (the person who rents the courts and recruits walk-ins, not the venue owner); one tap to call | Owner 2026-11-17 |
| L-16 | Real-time chat box with the **host** (not the venue owner) | Owner 2026-11-17 |
| L-18 | Discovery list: all open play sessions in Ho Chi Minh City, filter by area, level, price, travel distance (like hotel booking) | Owner 2026-11-17; scheduled as F22 Game list in S07 (2026-12-01; level filter left out: a game has no level yet) |
| L-19 | One standard error-code catalogue for every hop: browser → gateway, service → service (`/internal/v1/**`) and calls to third-party APIs (if any): code names, HTTP status, retry/timeout meaning, how a downstream error is mapped. Today `common-web` `ErrorCode` covers gateway and services only | Owner, 2026-11-18 (public game page review) |
| L-17 | Keycloak / OIDC for accounts (signup, recovery, MFA); trigger: before public signup | Conversation 2026-11-17 |
| L-20 | App navigation: about 5 items in a top bar on desktop, 4–5 items in a bottom bar on phones; each item is added when its feature ships (relates to F16 "bottom navigation"). Mocked up in F20 only | Owner 2026-11-18 |
| L-21 | Home page lists open walk-in games within 3 km when the visitor allows location (about 10 items); without permission it asks first. Extends L-18. Privacy to design: location used only to sort/filter, not stored | Owner 2026-11-18 |
| L-22 | "Find courts near you" opens the real-time map (L-14); the player picks a court on the map or from the list | Owner 2026-11-18 |
| L-23 | Game detail page for discovery: who the host is, group name, distance (km), venue/court name, price and the facts of today's public page. Needs a privacy decision: showing the host's name publicly changes the public DTO (§3, §13) | Owner 2026-11-18 |
| L-24 | Join request flow: player taps Join (after chatting, L-16) → the host is notified → the host accepts while slots are left → the player is notified "registered". Close to the MVP guest approval (F04 + F07: guest `PENDING` → host approves); notifications need the event/real-time work (Kafka, OD-17) | Owner 2026-11-18 |
| L-25 | Animations, built last when the backend flows work: cinematic transition "stepping onto the court" when opening a game from the map/list; smash/defend animation with the "registered" message when the host accepts | Owner 2026-11-18 |
| L-26 | Slow down password spraying and credential stuffing across many emails: a per-source or global limit on `/auth/login` (needs a trusted way to know the client address behind the proxy, plus a decision on the denial-of-service trade-off of a global limit); also limit concurrent password checks in auth-service | Security review of Account login, 2026-11-18  Absorbed by F27 Security baseline (design §5.3: per-address limit, global failed-login budget, concurrency cap on password checks) |
| L-27 | Map on a 320px phone: the zoom buttons (+/−) cover the marker in the top-left corner so it is hard to tap; move or space the controls | Phone check of every page, 2026-12-09 (owner chose later backlog, Long title overflow D-3) |
| L-28 | Price on a 320px phone: "₫" sits alone on a second line ("Men 80.000 ₫ · Women 70.000" / "₫"); keep the amount and "₫" together | Phone check of every page, 2026-12-09 (owner chose later backlog, Long title overflow D-3) |
| L-29 | "Got a game link?" on the home page becomes usable: tap it → a text box opens → the visitor pastes the host's link (or the short code) → "Open" goes to `/g/:publicCode`. Only the code is taken from the text; a link to another site shows an error (no open redirect). Frontend only; new copy needs approval | Owner 2026-12-10 (the panel is text only today). **Now feature F26 "Game link box"** (`DONE` 2026-12-10, `planning/sprint07-discovery/game-link-box/`) |
| L-30 | Find a game needs an account, except games the host marks **Public** (OD-33…OD-35); the game link `/g/:code` and guest check-in stay open to everyone. Needs public signup (L-33) first, otherwise only seeded accounts could use Find a game | Owner 2026-12-10 |
| L-31 | Security baseline before any deployment (target OWASP ASVS 5.0 level 1 plus selected level 2): HSTS and Content-Security-Policy at the proxy (CSP first as report-only), rate limit in two layers (proxy per IP + gateway) and a global failed-login budget across emails (absorbs L-26), trust forwarded client-IP headers only from the own proxy, audit log of host actions, CI scanning (Dependabot, OSV-Scanner), every GitHub Action pinned by commit SHA and images by digest (Trivy actions were compromised in March 2026, CVE-2026-33634), production Compose publishes only 80/443, secrets as files, encrypted off-site backups with a tested restore, one DB user per service (OD-39) | Owner 2026-12-10; research report 2026-12-10  **Now feature F27 "Security baseline"** (`DONE` 2026-12-11, `planning/sprint08-hardening/security-baseline/`); the proxy-level items (HSTS enforcement, proxy rate limit, production Compose, backups and restore test) moved to L-32 (D-1, approved 2026-12-10) |
| L-32 | Staging deployment: VPS in Vietnam (OD-32), Caddy with automatic HTTPS, CD via GitHub Actions → GitHub Container Registry (images tagged by commit) → SSH → `docker compose pull && up -d`, backup before each deploy, fake demo data only. Owner learns by doing, step by step | Owner 2026-12-10. **Now feature F28 "Staging deployment"** (design approved 2026-12-11, `planning/sprint08-hardening/staging-deployment/`) |
| L-33 | Public signup with email and an emailed OTP (reuses the password-reset mail flow): same answer whether the email exists or not, account created only after the code is verified, password rules per NIST SP 800-63B Rev 4, consent to personal-data processing per purpose with proof stored (Law 91/2025, Decree 356/2025). Relates to L-11 (abuse controls) | Owner 2026-12-10 |
| L-34 | Sign in with Google (OIDC) in the gateway (OD-36): account keyed on Google `sub`, never merged by email alone (account pre-hijacking); linking to an existing password account asks for that password. Google brand verification needs an own domain, a home page, a privacy policy link and a support email | Owner 2026-12-10 |
| L-35 | Legal readiness before a public launch: privacy policy and terms (new copy), consent records, processing impact dossier (Form 10) unless exempt, 72-hour breach notice process, legal form (OD-38), lawyer questions from the local research report (`docs/reports/`, not in git, Windows machine). Check Decree 147/2024 again before chat, public profiles or comments (they may make the app a "social network": legal entity, phone verification, `.vn`, 2-year logs) and before ads or payment (e-commerce Law 122/2025, Advertising Law amended by 75/2025) | Owner 2026-12-10; research report 2026-12-10 |
| L-36 | Production launch on a public domain: extends the pilot gate in L-01; domain (`.vn` or `.com`), SPF / DKIM / DMARC for OTP mail, a transactional mail provider, map tiles moved per OD-31. Needs L-31, L-33 and L-35 first | Owner 2026-12-10. **Added 2026-12-11 (Staging deployment D-6, D-7, D-12):** decide the proxy-level rate limit, encrypted off-site backups (object storage in Vietnam, e.g. BizFly / VNPT / Viettel) and an outside uptime monitor here. **Added 2026-12-15 (Public signup review):** also L-41 (shared password-hashing limit), L-42 (terse Postgres error log), L-43 (IPv6 /64 rate-limit key), L-44 (members route with identity token) |
| L-37 | Two UX modes: off the court players browse freely; on the court the host does each step with one tap (Suggest, Confirm, Start, Finish; large buttons, little text; Undo for a few seconds instead of a confirm dialog — needs approval) and a player sees at a glance "Court 2, you are next". Starts with a tap count per main task on every existing page and mockups for approval. Relates to L-20 and L-25 | Owner 2026-12-10 |
| L-38 | OTP by phone number, chosen by the user instead of email (OD-37), with SMS pumping defences: +84 only, limits per number / IP / device, growing resend delay, CAPTCHA, verified email first, watch codes verified ÷ codes sent | Owner 2026-12-10 |
| L-39 | Kafka + notifications (push when a match starts, mail) together with performance work: load test, p95 latency, connection pools, query plans and indexes before any cache. Rate limiting does not wait for this (it is in L-31) | Owner 2026-12-10 |
| L-40 | User guides: short first-use hints on each screen and a `/help` page for hosts and for players with screenshots; written after L-33 and L-37 so it does not need rewriting | Owner 2026-12-10 |
| L-41 | One shared limit on password-hashing work across login, password reset and signup: today only login is capped by the 8-slot semaphore in auth-service; signup and reset run BCrypt outside it (review finding P5 of Public signup). Needed before the production launch | Owner 2026-12-15 (Public signup review). Referenced from L-36 |
| L-42 | Terse PostgreSQL error logging on servers so a duplicate-email race does not write the email into the database log: with the default `log_error_verbosity`, a unique violation logs `DETAIL: Key (lower(email::text))=(<email>) already exists.` (seen in the dev database log 2026-12-15). Candidate setting: `log_error_verbosity = terse` (effect on the DETAIL line: **not verified**; check on the server's Postgres 18 before relying on it) | Owner 2026-12-15 (Public signup review, P6). Referenced from L-36 |
| L-43 | Rate-limit key per IPv6 /64 prefix instead of the full address, so one person with a whole /64 cannot get around the per-address limits | Owner 2026-12-15 (Public signup review, P10). Referenced from L-36 |
| L-44 | Internal `POST /internal/v1/players/members` takes the identity token instead of trusting the `userId` in the body; joins the already planned move of the older internal routes to the identity token | Owner 2026-12-15 (Public signup review, P10). Referenced from L-36 |

## 7. Risks

| Risk | Effect | Mitigation |
|---|---|---|
| Spring Boot 4 / Spring Security 7 are newer than most tutorials | Wrong API usage copied from older examples | Check the official reference for each API; integration tests prove the behavior |
| CSRF token changes after login/logout | SPA writes fail with 403 after login | Client fetches a new token after login/logout and retries once on `CSRF_TOKEN_INVALID` (F01, F03) |
| Double tap / two host tabs on confirm | Duplicate or half-written match | Session row lock + partial unique indexes + 409 (F10) |
| Repo on `/mnt/d` under WSL | Slow file watching | Already handled with `VITE_USE_POLLING` and DevTools polling |
| Research ideas creeping into the MVP | Scope growth | Later backlog only; `scope-guardian` review per feature |
| A new feature changes the app's legal category (chat, public profiles or comments → "social network" under Decree 147/2024; ads; payment) | Licence, legal entity, phone verification, `.vn` and Vietnam hosting become mandatory | Legal check (L-35) in the design of any such feature, before Gate 1 |
| A compromised GitHub Action or image steals CI secrets (tj-actions March 2025, Trivy March 2026) | Leaked deploy keys or database passwords | Pin actions by commit SHA and images by digest; least-privilege CI tokens (L-31) |
