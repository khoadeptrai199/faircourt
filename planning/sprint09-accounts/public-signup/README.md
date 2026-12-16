# F29 — Public signup

| Field | Value |
|---|---|
| Sprint | S09 Accounts (placement chosen by the owner 2026-12-14) |
| Status | `DONE` |
| Blueprint | §15 ("Before wider public signup, add account verification/recovery and abuse controls"), §11 and §13 (public signup is out of the MVP: owner-approved addition, roadmap order 2026-12-10), §3, §7, §12; OWASP Authentication and Forgot Password cheat sheets; NIST SP 800-63B Rev 4 (passwords); Law 91/2025 and Decree 356/2025 (consent) |
| Depends on | F03 (Account login), F21 (Password reset: emailed code flow and mail sending), F27 (Security baseline: rate limits) |
| Waiting for | — (merged into `main` as PR #46; the owner's visual check T13 / AC-08 stays open, see the decision log) |
| Suggested branch | `feature/public-signup` |
| Last updated | 2026-12-16 |

Docs: [design.md](design.md) · [implement.md](implement.md) (Gate 2 plan approved 2026-12-15; build, evidence and review fixes) · [review.md](review.md) (round 1, 2026-12-15)

## Goal

A person without an account can create one with their email address: they enter the email, receive a one-time code by
email, enter the code, choose a password and accept the personal-data consent, and can then sign in like a seeded
account. Nobody can use the signup form to find out which emails already have an account, and the form cannot be used to
flood an inbox.

This is step 4 of the order the owner approved on 2026-12-10 (ROADMAP §4.1); the backlog item is L-33. It is needed by
Find a game for signed-in players (L-30) and Sign in with Google (L-34).

## Scope

- In: a "Create account" entry from the login page; a page to ask for a code; a page to enter the code, the new password
  and the consent; signup emails; auth-service tables and routes (reusing the password-reset code pattern); the same
  answer whether the email already has an account or not (the account owner gets a "you already have an account" mail
  instead); the account is created only after the code is verified; password rules per NIST SP 800-63B Rev 4 (as the
  password-reset rules); limits per email and per address (reusing the Security baseline rate limits); the player
  profile the new account needs to join games; a consent record per purpose with proof stored (what was accepted, the
  text version, the time).
- Consent wording (owner 2026-12-14): build the consent checkbox and the stored proof now; the wording is a placeholder
  marked for lawyer review; the final wording comes with Legal readiness (L-35).
- Out: Sign in with Google (L-34); phone-number OTP (L-38); privacy policy and terms pages and final legal wording
  (L-35); Find a game for signed-in players (L-30); email change, account deletion, MFA, CAPTCHA (L-11 / later); real
  SMTP and a production mail provider (L-36). On staging there is no mail (Staging deployment design), so signup cannot
  be completed there.

## Acceptance criteria (approved with the design 2026-12-15)

| ID | Observable criterion | Verification |
|---|---|---|
| AC-01 | Asking for a signup code with a new email, with an email that already has an account, and with an email over its limit gives the same answer (`202 {}`, about the same time); the new email gets a code mail, the existing one gets a "you already have an account" mail, the throttled one gets none | IT + mail catcher |
| AC-02 | A correct code, a valid password, a display name and the consents create exactly one account and its member player profile with that name (no level until a host sets it, OD-40 = a); the person can then sign in | IT + live check |
| AC-03 | No account exists before the code is verified; a wrong, expired, used or replaced code, no pending signup, and an email that already has an account all give the same `401` body; after 5 wrong tries the code is dead | IT |
| AC-04 | Code requests are limited per email (1 per minute, 3 per hour: same `202`, no row, no mail) and per client address (gateway: `429` with `Retry-After`, the same whatever the email) | IT |
| AC-05 | Signup without every required consent is refused (`400`); an outdated consent text version is refused (`409`, row counts unchanged); the stored consent rows show the purpose, the text version and the time; no code, password or non-account email appears in logs or the database in plain text | IT + log check |
| AC-06 | New routes are in the gateway route table and the access matrices; a signed-in caller cannot use them to change another account | GatewayAccessMatrixIT / AccessMatrixIT |
| AC-07 | Password rules enforced on server and form: at least 15 characters, at most 72 bytes (refused, never cut), not the email, not a common password; the same minimum of 15 now applies to Password reset (OD-46 = b); existing passwords keep working | IT + visual |
| AC-08 | The signup pages are usable at 320 / 375 / 1280 px | visual (owner) |
| AC-09 | Signup switch: off by default outside the local profile; when off both routes answer `404` for every email, write no row and send no mail, and the page says signup is not open | IT + config test |
| AC-10 | Failure and race: player-service down → `503`, no account and no consent row, the code still works on retry; two parallel finishes with one code → exactly one account and one profile | IT |
| AC-11 | A member join by an account that is not the game's host starts `PENDING` and the host can approve it; the game's own host joins `READY` (OD-42 = b, deliberate deviation from §11, also for seeded members) | IT |

## Design notes

Expected to reuse the Password reset pattern in auth-service (hashed single-use code, tries, per-email limits, the
same answer for known and unknown emails), the Security baseline rate limiter in the gateway, and the existing
auth-service → player-service internal call pattern if a player profile must be created (a cross-service write needs an
explicit compensation step and a failure test, AD-16). Filled in fully in `design.md`.

## Open decisions

All decided by the owner on 2026-12-15 (Gate 1). Product questions are in [ROADMAP §5](../../ROADMAP.md#5-open-decisions)
with options; technical choices D-1…D-10 (all approved as recommended)
are in [design.md §10](design.md#10-open-decisions-and-assumptions).

| ID | Question | Decision | Status |
|---|---|---|---|
| OD-40 | What does a new account's player profile hold, and who sets the first level? | (a) Display name only; a host sets the first level (as members today) | DECIDED 2026-12-15 |
| OD-41 | Can a new account host games straight away? | (a) Yes, §11 unchanged | DECIDED 2026-12-15 |
| OD-42 | How does a self-signed-up account enter a game it joins? | (b) Every member join starts `PENDING` except the game's own host (deviation from §11, seeded members included) | DECIDED 2026-12-15 |
| OD-43 | Minimum age at signup (legal threshold not verified) | (a) No age question now; signup stays off on every server until Legal readiness decides | DECIDED 2026-12-15 |
| OD-44 | Is signup switched by a setting? | (a) Yes: on only in the local profile, off by default elsewhere | DECIDED 2026-12-15 |
| OD-45 | Which consent purposes are recorded? | (b) Two required purposes: account (email) and play (name and host-recorded level shown to hosts) | DECIDED 2026-12-15 |
| OD-46 | Password minimum length: NIST 15 vs Password reset's 12 | (b) 15 for new passwords in signup and reset; keep the 72-byte cap | DECIDED 2026-12-15 |

## Decision log

| Date | Decision | Source |
|---|---|---|
| 2026-12-14 | Feature created from L-33 (roadmap step 4) while Staging deployment waits for the server purchase. Owner chose a new sprint **S09 Accounts** for roadmap steps 4–6, and for consent: **build the mechanism now** (checkbox + stored proof: purpose, text version, time) with placeholder wording for lawyer review; final wording in Legal readiness (L-35). Status `BACKLOG` | Owner, conversation 2026-12-14 |
| 2026-12-15 | Design written (`design.md`: D-1…D-10, two new public routes, auth migration V4, auth-service as a new caller of the existing member-profile internal route, signup switch, copy table and mail texts) and task list drafted (`implement.md`); product questions registered as OD-40…OD-46. ACs sharpened (AC-01…AC-07) and AC-09…AC-11 added. Status `BACKLOG → DESIGN → WAITING_APPROVAL` | design-architect |
| 2026-12-15 | Gate 1 (spec) approved by the owner: D-1…D-10 as recommended; OD-40 a, OD-41 a, OD-42 b, OD-43 a, OD-44 a, OD-45 b, OD-46 b. Includes the two public routes, no automatic sign-in, auth migration V4, auth-service as a new caller of `POST /internal/v1/players/members`, the copy table (20 strings + 2 mails; consent texts stay "PLACEHOLDER:"), login title "Host login" → "Sign in". The owner accepted that OD-42 = b deviates from §11 ("Regulars enter as READY") and changes today's behaviour for seeded members who join through the app; OD-46 = b also raises the Password reset minimum to 15. AC-07 and AC-11 updated; task T16 added. Status `WAITING_APPROVAL → APPROVED` | Owner, main conversation 2026-12-15 |
| 2026-12-15 | Gate 2 (plan) approved by the owner: tasks T01–T16 and test cases TC-01…TC-51 in `implement.md` (TC-43 unused), including the end-to-end smoke step 2 change (the host approves the 8 members after they join). Status `IN_PROGRESS` | Owner, conversation 2026-12-15 ("Approve, start build") |
| 2026-12-15 | Owner decisions on review round 1: copy approved (2 strings), live-check data deleted, "I have a code" link kept, consent_record append-only (V5), hourly signup_request cleanup, 403 accepted, four launch items to backlog (L-41…L-44) | Owner, conversation 2026-12-15 |
| 2026-12-15 | Build loop finished: T01–T12, T14–T22 `DONE`, two review rounds (scope-guardian, privacy-reviewer on Opus; review.md), `scripts/precommit.sh` → PIPELINE OK, live checks on the rebuilt stack PASS. T13 (visual check) is the owner's. Status `IN_REVIEW` (Gate 3) | Claude, conversation 2026-12-15 |
| 2026-12-16 | Gate 3 (result) accepted by the owner: the work was merged into `main` as PR #46 and the owner asked for the feature to be marked done. The CI failure on the pull request was a transient Maven Central 429 while `spotless:check` downloaded the formatter, not a defect; the re-run and the CI run on `main` are green. **AC-08 stays `NOT VERIFIED`:** task T13, the owner's visual check at 320 / 375 / 1280 px, was not performed. Status `IN_REVIEW → DONE` | Owner, conversation 2026-12-16 ("mark it done") |
