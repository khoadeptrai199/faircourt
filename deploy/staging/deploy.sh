#!/usr/bin/env bash
# Deploy one commit to staging (Staging deployment feature, design 5.5).
#
# The only command the CI deploy key may run: its line in ~deploy/.ssh/authorized_keys starts with
#   command="/opt/faircourt/deploy.sh",restrict
# so whatever the client asks for arrives here in SSH_ORIGINAL_COMMAND and is checked, never executed.
# By hand on the server (first deploys, rollback without GitHub):  /opt/faircourt/deploy.sh <40-character commit SHA>
#
# Steps: refuse anything that is not one commit SHA -> one deploy at a time (lock) -> database dump (stop if it
# fails) -> pull -> up with IMAGE_TAG=<sha> (waits until every container is healthy) -> smoke check through Caddy ->
# IMAGE_TAG=<sha> in .env -> deployed.log.
# No automatic rollback and no retry: on failure the run is red and the owner decides (dispatch the previous SHA).
set -euo pipefail

FAIRCOURT_DIR="${FAIRCOURT_DIR:-/opt/faircourt}"

requested="${SSH_ORIGINAL_COMMAND-${1-}}"
if ! [[ "$requested" =~ ^[0-9a-f]{40}$ ]]; then
  echo "deploy.sh: refused. Expected exactly one commit SHA (40 lowercase hex characters) and nothing else." >&2
  exit 2
fi
sha="$requested"

cd "$FAIRCOURT_DIR"
compose() { docker compose --project-directory "$FAIRCOURT_DIR" "$@"; }
log() { printf '[deploy %s] %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }

# One deploy at a time on this server, whoever starts it (the workflow, a second SSH call, or by hand).
exec 9> "$FAIRCOURT_DIR/.deploy.lock"
if ! flock -n 9; then
  echo "deploy.sh: another deploy is running; try again when it has finished." >&2
  exit 75
fi

staging_host="$(grep -E '^STAGING_HOST=' .env | tail -n 1 | cut -d= -f2-)"
if [ -z "$staging_host" ]; then
  echo "deploy.sh: STAGING_HOST is missing in $FAIRCOURT_DIR/.env" >&2
  exit 1
fi

log "commit $sha: database dump first"
"$FAIRCOURT_DIR/backup.sh" pre-deploy "$sha"

# The new tag is given to Compose through the environment (it wins over .env) and written into .env only after the
# smoke check passed. A failed deploy therefore leaves .env on the last good commit, and the next plain
# `docker compose up` (certificate switch, secret rotation) goes back to that commit instead of the failed one.
export IMAGE_TAG="$sha"

# A tag is one commit and never changes, so an image already on the server (e.g. a rollback) is not pulled again.
log "pulling images"
compose pull --quiet --policy missing

# --remove-orphans stops containers of services no longer in the file; it deletes no volume.
log "starting (waits for every health check, at most 5 minutes)"
compose up -d --remove-orphans --wait --wait-timeout 300

# Smoke check through Caddy, with the real address or host name and its certificate (127.0.0.1 = this server).
# --connect-to works for an IP address as well as a host name. With TLS_ISSUER=internal (fallback certificate) the
# certificate is not publicly trusted, so it is not checked. SMOKE_PORT / SMOKE_INSECURE exist only for the local
# dry run (loopback port, Caddy's internal certificate).
port="${SMOKE_PORT:-443}"
curl_opts=(--silent --show-error --fail --max-time 15 --connect-to "${staging_host}:${port}:127.0.0.1:${port}")
tls_issuer="$(grep -E '^TLS_ISSUER=' .env | tail -n 1 | cut -d= -f2- || true)"
if [ "${SMOKE_INSECURE:-}" = 1 ] || [ "$tls_issuer" = internal ]; then
  curl_opts+=(--insecure)
fi
base="https://${staging_host}:${port}"
log "smoke check $base"
# Bodies are read in full first: grep -q in a pipe could stop curl early and fail the pipe under pipefail.
page="$(curl "${curl_opts[@]}" "$base/")" || page=""
if [[ "$page" != *'<div id="root">'* ]]; then
  echo "deploy.sh: smoke check failed: / did not answer with the app" >&2
  exit 1
fi
csrf="$(curl "${curl_opts[@]}" "$base/api/v1/auth/csrf")" || csrf=""
if [[ "$csrf" != *'"token"'* ]]; then
  echo "deploy.sh: smoke check failed: /api/v1/auth/csrf did not answer" >&2
  exit 1
fi

log "smoke check passed: recording IMAGE_TAG in .env"
if grep -qE '^IMAGE_TAG=' .env; then
  sed -i -E "s/^IMAGE_TAG=.*/IMAGE_TAG=$sha/" .env
else
  printf 'IMAGE_TAG=%s\n' "$sha" >> .env
fi

printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$sha" >> "$FAIRCOURT_DIR/deployed.log"
log "deployed $sha"
