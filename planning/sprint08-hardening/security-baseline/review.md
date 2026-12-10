# F27 review — Security baseline

Reviews run on 2026-12-10 on branch `feature/security-baseline` (nothing committed; the working tree is the change).
Reviewers: `scope-guardian` (spec and scope) and `privacy-reviewer` (privacy and authorization), both read-only and
without having written the code. Design: [design.md](design.md). Plan and evidence: [implement.md](implement.md).

Result after the fixes below: **no open high or medium finding**. Everything either fixed in this feature, or recorded
as a deviation / pre-deployment gate item for the owner.

## 1. Scope review

Clean: no new route, no new response field, no new runtime dependency (`backend/pom.xml` and `frontend/package.json`
untouched), one new copy string (the approved one), no new service, nothing from the blueprint's "explicitly later"
list, `README.md` still empty, `backend/legacy/` untouched, no Flyway migration added, edited, renamed or deleted, and
no deletion of any kind (`git diff --diff-filter=DR` empty).

| # | Finding | Severity | Resolution |
|---|---|---|---|
| S-1 | `ALTER DEFAULT PRIVILEGES` written without `IN SCHEMA <svc>`, so the application role would gain rights on anything its migration role creates in any schema (design §4 says `IN SCHEMA`, "nothing anywhere else") | spec deviation | **Fixed**: the init script now creates each schema (`CREATE SCHEMA IF NOT EXISTS <svc> AUTHORIZATION fc_<svc>_migrate`), the default privileges are schema-bound again, and the old global defaults are revoked on re-run |
| S-2 | `GRANT CREATE ON DATABASE` to every migration role (not in the design) | spec deviation | **Fixed**: replaced by `REVOKE CREATE ON DATABASE … FROM fc_<svc>_migrate`. Proved on the running stack: `fc_auth_migrate` creating a schema now gets "permission denied for database faircourt" |
| S-3 | The two role files are shell scripts, while the design and `CLAUDE.md` said `.sql` | spec deviation | **Recorded** (implement.md deviation 15) and `CLAUDE.md` corrected: a plain `.sql` file in the Postgres init folder cannot read the passwords from the environment |
| S-4 | The auth-service concurrency cap (design §5.3, second half of L-26) was not implemented | missing work | **Fixed**: `AccountVerifyService` now verifies passwords inside a fair semaphore (`faircourt.verify.max-concurrent: 8`, `max-wait: 2s`); a caller without a permit gets `503`, which the gateway already maps through its "5xx from auth-service" path. 4 unit tests |
| S-5 | The OSV-Scanner commit SHA and the image digests were claimed but not recorded as evidence | evidence | **Fixed**: the four index digests are written into implement.md, and the action SHA is recorded with its source (GitHub release and tag pages, 2026-12-10) and marked not verified by a local command |
| S-6 | Task statuses and the acceptance table were stale; ROADMAP still said `WAITING_APPROVAL` | tracker | **Fixed**: statuses, evidence and the ROADMAP row updated |
| S-7 | New test helpers and per-service test configuration were not listed in the Files table | tracker | **Fixed**: listed |
| S-8 | A pre-existing `.env` now fails `docker compose up` until the eight `FC_*` keys are added, and an existing database needs one `./scripts/db-roles.sh` run | operational | **Recorded** (implement.md deviation 17) and reported to the owner |
| S-9 | `SecretFileIT` is named `*IT` but runs without `@IntegrationTest` and without a database | convention | **Recorded** (implement.md deviation 19): TC-20 is covered at Spring-configuration level, not by starting a service with a mounted secret file |
| S-10 | `scripts/db-roles.sh` changes ownership of existing schemas, tables, sequences and views | informational | **Recorded** (implement.md deviation 16): nothing is dropped, the `faircourt` superuser keeps every right, rollback stays "put the old user name back" |

## 2. Privacy and authorization review

Clean: audit lines carry ids and enum values only (asserted against a forbidden-strings list); the two new log lines
carry the truncated address and never an email; actors come from the signed identity token, never from path or body;
route rules, CSRF and CORS unchanged; the new filter can only short-circuit with `429` and never lets a write through
unauthenticated; `429` answers are identical for known and unknown emails and for known and unknown routes; the
database roles narrow access; the CI workflow uses `pull_request`, is SHA-pinned and read-only.

| # | Finding | Severity | Resolution |
|---|---|---|---|
| P-1 | The rate-limit group was taken from the raw, undecoded URI, so a different spelling of a path would fall into the wide group | medium as reported | **Partly disproved, partly fixed.** Measured against the running gateway: `%6Cogin` and `%61uth` were **already** limited as authentication requests (the path matcher compares decoded segments), so the reported 30× bypass did not exist. A real gap did exist for the **trailing slash** (`/api/v1/auth/login/`: 12 requests, no `429`). Fixed with a shared `RequestPath` helper (decode, collapse repeated slashes, clean dot segments, strip the trailing slash) used by the rate-limit filter and the body-limit filter. After the fix every spelling hits `429` on the 11th request. Double slashes, dot segments and path parameters are rejected by the security firewall before any filter |
| P-2 | `ClientAddress` could trigger a DNS lookup for a hostname-shaped `X-Forwarded-For` value, and the javadoc claimed it never resolves names | low | **Fixed**: only real IPv4 and IPv6 literals are parsed (`InetAddress.ofLiteral`, no resolution path), javadoc corrected, unit tests for hostname-shaped and garbage values added |
| P-3 | One successful login exempts the whole truncated address (/24) from the global failed-login budget for 24 h, so anyone holding a valid account — including the public demo login — is exempt | low | **Accepted trade-off of decision D-2, recorded.** Added to the pre-deployment gate (ROADMAP L-01): the demo seed must be off and the demo password changed before any deployment |
| P-4 | Each migration role could create schemas anywhere in the shared database | low | **Fixed** — same change as S-2 |
| P-5 | `/actuator/health` answers now carry no `Cache-Control` at all (the default writer is disabled, and `no-store` is written only for `/api/**`) | informational | **Recorded**: the health body holds no personal data |
| P-6 | The audit `actor` for a stored skill assessment comes from the internal request body, not from a re-derived identity | informational | **Recorded**: the gateway never routes `/internal/v1/**`, and only the log line is affected, not an authorization decision |

### Tests added because of the reviews

- every spelling of the login path lands in the authentication group (`RateLimitIT`);
- the rate-limit log line holds the truncated address but neither the email nor the full address (`RateLimitIT`);
- the shipped configuration really has an empty trusted-proxy list, so a forwarded header is ignored
  (`DefaultClientAddressIT`);
- hostname-shaped and malformed forwarded values are never resolved (`ClientAddressTest`);
- a migration role cannot create a schema anywhere else (`DatabaseRoleIT`);
- the password-verification cap: defaults, refusal with `503` after the wait, a waiting caller proceeding, permits
  reusable (`AccountVerifyConcurrencyTest`).

## 3. Still open for the owner (nothing blocking)

- Pre-deployment gate items added by this feature: demo seed off and demo password changed (P-3); the proxy must send
  the app's Content-Security-Policy and enforce HSTS (design §5.1, §5.2); a real reverse proxy must be entered in
  `faircourt.security.trusted-proxies` before the forwarded-address rule does anything (AC-05 is unit-level only).
- Not verified in this feature: a run on the Mac; a brand-new Postgres volume (the init script was proved in a
  throwaway container, the volume on this machine was not deleted); a real Docker secret file mounted in a running
  container; the OSV-Scanner job itself, which first runs when the pull request is opened.
- One-time step on any machine that already has a database: run `./scripts/db-roles.sh` once (and once more if its
  `faircourt_test` schemas were dropped by an older test run).
