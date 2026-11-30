# F15 design — End-to-end smoke test + acceptance check

Status: `APPROVED` (2026-11-30, by owner: all recommendations)

Branch: `feature/e2e-smoke-test`, cut from `feature/host-assessment` at `16fc406` (the player-loop features are not merged to `main` yet; review base = `feature/host-assessment`).

## 1. Summary

Today every service has its own integration tests with the other services replaced by stubs, and the whole flow across gateway → auth → player → playmatch → rating has only been checked by throw-away scripts on my machine (not in the repo).

After this feature:

- **One committed, repeatable end-to-end smoke test** walks blueprint §0 steps 1–5 against the **running** Compose stack through the gateway, with separate cookie jars for anonymous, host, guest and another signed-in player, plus the player-loop extras (own assignment, feedback, host assessment).
- It is a Java test module `backend/tests/e2e-smoke` (JDK `HttpClient`, JUnit, AssertJ and the existing `JsonAllowlist` — no new library). It runs **only on request** in the existing `backend-test` container on the Compose network (`http://gateway:8080`), so the normal `mvn verify` and the pre-commit pipeline stay as fast as today.
- **§0 step 6** (restart without deleting volumes) and the **§17 checklist** are run with `/acceptance-check` and recorded line by line in `implement.md` (`README.md` stays empty by owner decision).

Reusable piece: the smoke module is what CI (F17) can run later against a Compose stack.

## 2. Blueprint references

- §0 "Required end-to-end demonstration" steps 1–6 (quoted in full in the feature README source).
- §0: "Run meaningful automated checks: backend matching rules and authorization/DB integration tests, frontend build, and at least one browser or HTTP-level smoke test of the host/guest flow. Check 375px phone and desktop layouts visually when browser tooling is available. Record commands and pass/fail results in the final handoff."
- §0 step 5: "An anonymous request and a different signed-in player's request cannot read the guest's assignment or call host write routes. An invalid/stale host confirmation receives a useful `409`, not a half-written match."
- §0 step 6: "Restart Compose without deleting volumes: the session and finished match remain. Host and guest pages still load. Guest browser cookie remains valid until its configured expiry."
- §17 "Scope acceptance checklist" (nine lines).
- §7: "one browser happy-path test on a phone-sized viewport" (see D-2).

## 3. API contract

No new route, no change to any route. The test uses only the public `/api/v1` routes through the gateway.

## 4. Data

- No migration. The test writes through the API only (no SQL writes).
- **Step 1** reads the seeded sample game (read-only).
- **Steps 2–5** use a **fresh game the host creates in the test** (2 courts, doubles), joined by the eight seeded member accounts (`player1…8@faircourt.local`) → eight Ready players, plus one guest through the real join flow. So repeated runs never pile guests or matches into the demo game (D-1).
- Data left behind per run: one game with its attendance, two matches and one feedback/assessment row. No clean-up step (deleting needs owner consent; local data only). `docker compose down -v` stays the owner's manual reset.

## 5. What the smoke test checks (one test class, ordered steps)

| Step | Check |
|---|---|
| 1 | Anonymous `GET /api/v1/public/games/{seededCode}` → 200; title, venue, times, 2 courts; `JsonAllowlist` = public keys only (no names, bands, attendance or match ids, guest tokens) |
| 2 | Host logs in; creates a game; 8 members join; board shows 8 `READY`. Guest jar: CSRF bootstrap, check-in → 201 `PENDING` "Waiting for host approval"; guest `/me` = `PENDING` |
| 3 | Host approves the guest; suggestions → one court; if the guest is not in it, host swaps the guest in (replace one player of the proposal) before confirming; confirm → 201 `PLANNED` on court 1. Host board shows the four; guest `/me` = own `matchNo`, `courtNo` 1, `PLANNED` and nothing else (`JsonAllowlist`) |
| 4 | Host starts → guest `/me` `PLAYING`/`ACTIVE`; host finishes → guest `READY`, `feedbackDue` set; guest answers feedback → 201, second answer 409; host asks suggestions again → 200 with a proposal; none of the four is in two unreleased matches (board check) |
| 5 | Anonymous: guest's `/me` 401, host board 401, host writes 401. Another signed-in player (member not in this game): `/me` 404, host board 403, approve/confirm/start/assess 403. Stale confirm: confirm a lineup with a player who is already in a planned match → 409 `MATCH_CONFLICT`, board before = board after (no half-written match) |
| extra | Host sets the guest's level (assessment) → 201; board shows it; public page and guest `/me` still without level |

Every request sends its jar's own cookies and the CSRF header from `GET /api/v1/auth/csrf`; no request carries ids as identity.

## 6. Components

| File | New/changed | Notes |
|---|---|---|
| `backend/tests/e2e-smoke/pom.xml` | new | module `e2e-smoke`; test dependencies already used elsewhere (JUnit, AssertJ, Jackson, `common-web` test-jar for `JsonAllowlist`); **failsafe skipped unless** `-Pe2e` |
| `backend/tests/e2e-smoke/src/test/java/com/faircourt/e2e/HostGuestFlowE2E.java` | new | the ordered steps of §5; base URL from `E2E_BASE_URL` (default `http://gateway:8080`); demo password from `DEMO_PASSWORD` |
| `backend/tests/e2e-smoke/src/test/java/com/faircourt/e2e/Browser.java` | new | tiny helper: one cookie jar (`CookieManager`) + CSRF bootstrap + JSON send/read |
| `backend/pom.xml` | changed | module line `tests/e2e-smoke`; profile `e2e` |
| `backend/Dockerfile` | changed | `COPY tests/e2e-smoke/pom.xml` line (dependency layer) |
| `compose.yaml` | changed | `backend-test` gets `DEMO_PASSWORD` and `E2E_BASE_URL` (defaults; no new `.env` variable) |

Run command (stack must be up):

```bash
docker compose --profile test run --rm --build backend-test mvn -B -pl tests/e2e-smoke -am -Pe2e verify
```

## 7. Frontend

No change. The §0 browser checks (375 px phone and desktop) are done by the owner during `/acceptance-check` (D-2) and by Responsive + accessibility polish.

### Copy

No new user-facing text.

## 8. Security and privacy checklist

- [x] Test uses demo credentials only from the environment (local `.env`), never written into code
- [x] No CSRF or security setting is loosened for the test
- [x] Privacy assertions on every non-host answer it reads (`JsonAllowlist`)

## 9. Test plan (draft — exact cases at Gate 2)

| TC | Covers | Case | Layer |
|---|---|---|---|
| TC-01 | AC-01 | `HostGuestFlowE2E` steps 1–5 + extras all pass against the running stack | E2E (on request) |
| TC-02 | AC-01 | The module is skipped in the default `mvn verify` / `scripts/precommit.sh` (no stack needed) | pipeline |
| TC-03 | AC-02 | §0 step 6: `docker compose down` then `docker compose up -d` (no `-v`): the game and finished match remain (board), host and guest pages load, guest `/me` still answers with the same cookie jar | `/acceptance-check` (commands + evidence) |
| TC-04 | AC-03 | Each §17 checklist line → PASS / FAIL / NOT VERIFIED with evidence | `/acceptance-check checklist` |
| TC-05 | AC-03 | 375 px and desktop views of public page, join, My game, host board, review | owner browser check |

## 10. Open decisions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 | Which game do steps 2–5 use? | (a) a fresh game the host creates each run; step 1 reads the seeded sample · (b) the seeded sample game itself (as §0 literally says) | **(a)**: repeatable; the demo game stays clean for your own demo. Deviation from §0's literal "sample session" for steps 2–5, recorded |
| D-2 | Browser test tool (open question "browser test tooling", option c) | (a) no browser automation now; HTTP-level smoke test + your manual 375 px / desktop check · (b) add Playwright (new dev dependency + browser image, ~hundreds of MB) | **(a)**: §0 accepts "browser **or** HTTP-level"; Playwright can come later with CI |
| D-3 | How is the smoke test started? | (a) separate module, only with `-Pe2e`, needs the stack up · (b) inside `scripts/precommit.sh` | **(a)**: the pre-commit pipeline must not depend on a running stack; a line in the pipeline guide/implement.md says when to run it |
| D-4 | Step 6 restart stops your running stack for a minute | run it as part of this feature's acceptance · skip | Run it (no `-v`, data kept); I tell you before |
| D-5 | Leftover test games | keep (no deletion) · add a clean-up | **keep**: deleting needs your consent; `docker compose down -v` stays your manual reset |

## 11. Out of scope

- Browser automation (D-2 b) → later, with CI.
- Responsive and accessibility fixes found during the checks → Responsive + accessibility polish (F16).
- Running the smoke test in CI → CI pipeline (F17).
- Private deployment and a real pilot evening (§17 step 5) → later.
