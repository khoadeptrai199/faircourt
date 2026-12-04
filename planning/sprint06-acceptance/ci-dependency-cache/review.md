# F24 review — CI dependency cache

## Reviewers

| Reviewer | Date | Scope reviewed | Verdict |
|---|---|---|---|
| `scope-guardian` | 2026-12-03 | `git diff 0826011^ HEAD` (head `dfd6bcf`) | CHANGES NEEDED (2 medium, 4 low, 1 info) |
| `privacy-reviewer` | 2026-12-03 | `git diff 0826011^ HEAD` + `backend/Dockerfile`, `frontend/Dockerfile`, both `.dockerignore`, `compose.yaml` blocks `backend-test` / `frontend` | NO ISSUES FOUND (2 low) |
| Owner | 2026-12-03 / 2026-12-04 | findings 1, 6, 7, 8; Gate 3 | Accepted all recommendations (2026-12-03); confirmed DONE after PR #29 merge (2026-12-04) |

## Findings

| # | Severity | Where (file:line) | Finding | Action | Status |
|---|---|---|---|---|---|
| 1 | medium | `implement.md` AC table, AC-01 row | AC-01 is `PASS`, but the design's oracle (design §3: "the check in TC-01 must look for `CACHED` in the log, not only a green run") was not used: TC-01 / TC-02 rest on indirect evidence (no new layer blobs in the cache API, shorter step times), and TC-04 (Compose / Buildx versions) is `NOT VERIFIED`. | Owner chooses: (a) set AC-01 `NOT VERIFIED (log lines not read)`; (b) keep `PASS` as owner-accepted on the cache-API evidence; (c) owner pastes the `CACHED` and version lines of run 2 (run 46855037535) and AC-01 stays `PASS` on that evidence. | `ACCEPTED (owner 2026-12-03: option b, PASS on cache-API evidence; TC-04 stays NOT VERIFIED)` |
| 2 | medium | `implement.md:1` | The file starts with stray table text (`` `DONE` (2026-12-02) | `` four times) before the `# F24 implementation` heading; present since `0826011`, the heading does not render. | Remove the stray prefix from line 1 (docs-only edit). | `FIXED` |
| 3 | low | `README.md` (feature) "Last updated"; `planning/README.md` "Last updated" | Both say 2026-12-02; the IN_REVIEW decision-log entry is 2026-12-03. Status itself agrees in all three places. | Set both to the date of the next status change. | `FIXED` (2026-12-03) |
| 4 | low | `implement.md:5` | Still says "rebase on `main` once that PR is merged"; the branch has since gone into `main` through PRs #24–#27. | Update the line to the actual history. | `FIXED` |
| 5 | low | `design.md` security checklist (two boxes) | "Actions pinned by SHA" and "no secret in image" are unchecked, though `implement.md` TC-10 / TC-11 record both as checked. | Tick both boxes with a pointer to TC-10 / TC-11. | `FIXED` |
| 6 | low | `.github/workflows/ci.yml` both compose commands | `--progress plain` is not in the design; recorded in `implement.md` as a deviation (log output only). | Owner confirms at Gate 3. | `ACCEPTED (owner 2026-12-03: log output only)` |
| 7 | low | `.github/workflows/ci.yml` "Buildx builder…" steps | `docker/setup-buildx-action` without inputs creates a docker-container builder whose BuildKit image is pulled by a moving tag (reviewer believes `moby/buildkit:buildx-stable-1`; not verified in the action source). That image builds every layer written to the shared cache and is the only unpinned part of the new chain. | Optional: pin `driver-opts: image=moby/buildkit:<ver>@sha256:<digest>`. A new pinned version needs owner approval; otherwise accept. | `ACCEPTED (owner 2026-12-03: no pin, avoids a hand-maintained version)` |
| 8 | low | `.github/workflows/ci.yml` "Expose the GitHub Actions cache token…" steps | `ACTIONS_RUNTIME_TOKEN` is exported to every later step of the job (those run repository code). No new attacker: anyone able to change that code already has that access; the token is not passed into the containers. | No change. Keep the order; never add `secrets.*` to these jobs. | `ACCEPTED (owner 2026-12-03: no change)` |
| 9 | info | `implement.md` Notes | The owner merged PR #26 before the revert (`main` held the throw-away pom comment about 6 h); the first attempt of run 4 failed, cause not read ("likely 429"). Both are recorded; the Known limit note says Maven retry would be a new decision. | None; optionally add a Later-backlog item for Maven retry. | `ACCEPTED (recorded)` |

Status: `OPEN` | `FIXED` | `ACCEPTED (owner, reason)`.

Checked without a defect (privacy-reviewer):

- Fork PRs: trigger `pull_request` (not `pull_request_target`), `permissions: contents: read`, no `secrets.` reference.
- Cache poisoning: GitHub isolates cache writes by ref; a PR run writes only under `refs/pull/N/merge`, can read but not write `main`'s cache; `main` never reads PR caches.
- Secrets in cached layers: build contexts `./backend` and `./frontend` do not contain the root `.env`; both `.dockerignore` files exclude `.env` / `.env.*`; DB and demo passwords reach containers only as runtime env.
- Pinning: both new actions pinned to 40-hex SHAs; reviewer re-ran `git ls-remote --tags`: `04d248b8…` = ghaction-github-runtime `v4.0.0`, `f87e5991…` = setup-buildx-action `v4.4.1`.
- Personal data in the planning docs: none found (grep for emails, usernames, local paths, IPs, passwords).

Scope check (scope-guardian): files exactly as in the design plus the `CLAUDE.md` Gate 1 line; no change to `compose.yaml`, Dockerfiles, `scripts/`, `.env.example`, `README.md`; only the two approved actions; `guards` job untouched; `backend/pom.xml` net diff empty; no deletion.

## Acceptance trace

| AC | Implementation | Test / check | Verdict |
|---|---|---|---|
| AC-01 | `compose.ci.yaml` (`type=gha`, scopes `backend-test` / `frontend`), `ci.yml` runtime + buildx steps | TC-01, TC-02 by cache API + step times (not log lines); TC-03 green runs; TC-04 `NOT VERIFIED` | `PASS` (owner-accepted, finding 1) |
| AC-02 | same | TC-05 / TC-06: run 3 and revert run each wrote 11 new blobs (138.6 MB), jobs green | `PASS` |
| AC-03 | override file only, CI-only | TC-07 config parses; TC-08 `PIPELINE OK`; TC-09 empty diff | `PASS` |
| AC-04 | SHA-pinned actions, `contents: read` | TC-10, TC-11; SHAs re-checked by privacy-reviewer | `PASS` |

## Gate

- Pre-commit pipeline: `PASS` (2026-12-02, WSL; `implement.md`). Not re-run in review (no code change since).
- README / `API Document` updated: no (not needed; `README.md` stays empty by owner decision 2026-11-17).
- Result: `PASSED` after fixes (2026-12-03): findings 2–5 fixed in docs; 1, 6, 7, 8 accepted by the owner; 9 recorded. Initial result was `CHANGES_REQUESTED` (findings 1 and 2).
- Not verified: GitHub Actions job logs (need a login; neither reviewer read them); the source of the two third-party actions at the pinned SHAs; the default BuildKit image tag of setup-buildx v4.4.1.
