#!/usr/bin/env bash
# Creates (or refreshes) the per-service database roles on a database that already exists.
# Security baseline feature, owner approved 2026-12-10; OD-39.
#
# A database created before this feature has only the shared `faircourt` user, and the Postgres image runs the files in
# postgres/init/ only when the data volume is created. So run this once per machine, with the stack up:
#
#   ./scripts/db-roles.sh
#
# It runs postgres/init/02-service-roles.sh inside the running Postgres container (the folder is already mounted
# there), against both `faircourt` and `faircourt_test`. The script only adds roles, grants and ownership; it drops
# nothing, and the existing `faircourt` user keeps every right it has today.
set -euo pipefail

cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "No .env found. Copy .env.example to .env first (blueprint section 0)." >&2
  exit 1
fi

# The role passwords live in .env (locally) next to the other development values.
set -a
# shellcheck disable=SC1091
. ./.env
set +a

required=(
  FC_AUTH_APP_PASSWORD FC_AUTH_MIGRATE_PASSWORD
  FC_PLAYER_APP_PASSWORD FC_PLAYER_MIGRATE_PASSWORD
  FC_PLAYMATCH_APP_PASSWORD FC_PLAYMATCH_MIGRATE_PASSWORD
  FC_RATING_APP_PASSWORD FC_RATING_MIGRATE_PASSWORD
)
missing=()
for name in "${required[@]}"; do
  if [ -z "${!name:-}" ]; then
    missing+=("$name")
  fi
done
if [ "${#missing[@]}" -gt 0 ]; then
  echo "Missing in .env: ${missing[*]}" >&2
  echo "Copy the FC_*_PASSWORD lines from .env.example into your .env and run this again." >&2
  exit 1
fi

if ! docker compose ps --status running --services | grep -qx postgres; then
  echo "The postgres container is not running. Start the stack first: docker compose up -d postgres" >&2
  exit 1
fi

docker compose exec -T \
  -e FC_AUTH_APP_PASSWORD -e FC_AUTH_MIGRATE_PASSWORD \
  -e FC_PLAYER_APP_PASSWORD -e FC_PLAYER_MIGRATE_PASSWORD \
  -e FC_PLAYMATCH_APP_PASSWORD -e FC_PLAYMATCH_MIGRATE_PASSWORD \
  -e FC_RATING_APP_PASSWORD -e FC_RATING_MIGRATE_PASSWORD \
  postgres bash /docker-entrypoint-initdb.d/02-service-roles.sh
