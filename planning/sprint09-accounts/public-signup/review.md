# F29 review — Public signup

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` | 2026-12-15 (round 1) | working-tree diff of `feature/public-signup` against the design and plan | 2 medium, 7 low findings (S1 to S9); code and doc fixes applied, owner decisions open |
| `privacy-reviewer` | 2026-12-15 (round 1) | same diff | 1 medium, 7 low, 1 info finding (P1 to P10); fixes applied, owner decisions open |
| Owner | | | OPEN |

## Findings

Round 1 (2026-12-15). Fix IDs F1 to F8 are in `implement.md` "Review fixes".

| # | Severity | Where | Finding | Action | Status |
|---|---|---|---|---|---|
| S1 | medium | live data (not code) | The first live check moved the old guest row "LiveCheck Lan" (attendance `d269e809-4593-4d9f-b011-c01c2c8d4d81`) from `PENDING` to `READY` by mistake; the route does not allow `READY` → `PENDING` | Owner 2026-12-15: delete all live-check data and set the row back to `PENDING`. Done in round 2 (implement.md "Round 2") | FIXED (owner decision 2026-12-15) |
| S2 | medium | `implement.md` | Stale evidence text contradicting later rows | F6: one truth per AC | FIXED |
| S3 | low | `SignupPage.tsx` | "I have a code" link shown before any request; the design does not list it | Owner 2026-12-15: keep the link | ACCEPTED (owner 2026-12-15, deviation kept) |
| S4 | low | auth-service | Switch off answered 400 before 404 for a malformed body | F5: `SignupSwitchFilter` | FIXED |
| S5 | low | gateway | `GET` on the signup paths answers `403` for a signed-in caller, plan TC-30 said `401` | Owner 2026-12-15: accept `403` for a signed-in caller (same split as the create-game row; nothing is forwarded either way). TC-30 text updated | ACCEPTED (owner 2026-12-15) |
| S6 | low | feature `README.md` | Docs line said `implement.md` was waiting for the owner | F6 | FIXED |
| S7 | low | `conventions.md`, `system-design.md` | auth-service table lists missed the new tables | F8 | FIXED |
| S8 | low | `implement.md` | 200 vs 201 wording of member join | F6 (internal route 200 with `created`; gateway 201 first, 200 repeat) | FIXED |
| S9 | low | gateway files, `MemberAttendanceService` | Comments broken by the formatter, one Javadoc line over 120 characters | F7 | FIXED |
| P1 | medium | `SignupVerifyPage.tsx`, `SignupPage.tsx` | Every 400 from `POST /auth/signup` showed "Choose a less common password." and cleared the passwords | F1: client mirror of the email and name rules (`lib/signupInput.ts`), generic error for those two cases; the 400 body cannot tell rules apart (same body, checked live), so the mapping is now true by construction. Copy question below | FIXED (copy question OPEN) |
| P2 | low | `SignupService.complete` | A row with `code_hash` NULL answered 401 without transaction A: a timing and DB-visible difference | F2 + IT | FIXED |
| P3 | low | `consent_record`, tests | (a) the app role has UPDATE and DELETE on `consent_record`; (b) the consent wording is not pinned next to its version | (b) F3 done; (a) Owner 2026-12-15: revoke. New auth migration `V5__consent_record_append_only.sql` (V4 not edited) plus the same revoke in `postgres/init/02-service-roles.sh`; `DatabaseRoleIT` checks INSERT and SELECT work, UPDATE and DELETE are refused | FIXED (owner decision 2026-12-15) |
| P4 | low | `SignupService.requestCode` | The 24 h prune of `signup_request` runs only when someone asks for a code | Owner 2026-12-15: scheduled cleanup. `SignupRequestCleanup` (`@Scheduled`, hourly fixed delay, injected Clock, logs a count); the prune at each code request stays; design wording updated | FIXED (owner decision 2026-12-15) |
| P5 | low | auth-service | BCrypt work on signup and reset is not capped by the 8-slot semaphore that guards login | Owner 2026-12-15: later, before the production launch. Backlog L-41 | BACKLOGGED (L-41, owner 2026-12-15) |
| P6 | low | PostgreSQL log | A unique violation on `ux_user_email_ci` is logged by Postgres with `DETAIL: Key (lower(email::text))=(<email>) already exists.` | Verified 2026-12-15: `docker compose logs postgres` holds such lines (from the integration tests in `faircourt_test`; the same race on the real database would log the real email). Settings: `log_min_error_statement = error`, `log_min_messages = warning`, `log_error_verbosity = default`. Nothing changed. Owner 2026-12-15: later, before the production launch. Backlog L-42 (setting effect not verified) | BACKLOGGED (L-42, owner 2026-12-15) |
| P7 | low | `PasswordRules`, `lib/passwordRules.ts` | Length counted in UTF-16 units, so an emoji counted twice | F4 + tests | FIXED |
| P8 | low | auth-service | Switch off: 400 / 415 before 404 | F5 | FIXED |
| P9 | low | player-service comments | "playmatch is the only caller" of the members route | F6 | FIXED |
| P10 | info | player-service, gateway | (a) the internal member-profile route trusts the `userId` in the body without an identity token (planned later move, as the other older internal routes); (b) the per-address rate limit treats one IPv6 address as one client: a person with a whole /64 can get around it | Owner 2026-12-15: both before the production launch. Backlog L-43 (IPv6 /64 rate-limit key) and L-44 (members route with identity token). Not changed now | BACKLOGGED (L-43, L-44, owner 2026-12-15) |

Status: `OPEN` | `FIXED` | `ACCEPTED (owner, reason)`.

### Owner answers (2026-12-15)

1. Copy approved: `Enter a valid email address.` (both forms) and `Use letters, numbers and spaces in your name.` (verify page). Now in `copy/en.ts` and the design copy table; the pages show them instead of the generic banner.
2. S1, S3, S5, P3(a), P4, P5, P6, P10: decided as in the table above.

## Acceptance trace

See "Acceptance evidence" in `implement.md` (one row per AC and layer). Open: AC-08 and AC-09 browser and visual checks (T13, owner).

## Gate

- Pre-commit pipeline: `PASS` (2026-12-15, Windows PC, WSL Ubuntu; `PIPELINE OK`, run after the round 1 fixes)
- README / `API Document` updated: yes (T15; no API shape changed by the fixes)
- Result: round 1 fixes done and every OPEN row answered by the owner on 2026-12-15 (round 2); status is changed by the coordinator
- Not verified: switch off on the live stack; the new frontend error paths in a browser; macOS arm64
