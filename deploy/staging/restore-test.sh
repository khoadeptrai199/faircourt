#!/usr/bin/env bash
# Restore test of one dump (Staging deployment feature, design 5.6).
#
#   restore-test.sh /var/backups/faircourt/<file>.dump
#
# Starts a throwaway Postgres container (same image as the live one, no network, its own new volume), restores the
# dump into it, and compares the row count of every table in the auth, player, playmatch and rating schemas with the
# live database. Prints one line per table; exits non-zero on any difference or error. Afterwards it removes the
# throwaway container and its volume, and only those. The live database is only read (SELECT count(*)).
# Staging is quiet, so counts taken right after a dump should match; a difference caused by activity in between is
# reported, not hidden.
set -euo pipefail

FAIRCOURT_DIR="${FAIRCOURT_DIR:-/opt/faircourt}"
SCHEMAS="'auth','player','playmatch','rating'"

dump="${1-}"
if [ -z "$dump" ] || [ ! -r "$dump" ]; then
  echo "usage: restore-test.sh <readable dump file>" >&2
  exit 2
fi
dump="$(readlink -f "$dump")"

cd "$FAIRCOURT_DIR"
compose() { docker compose --project-directory "$FAIRCOURT_DIR" "$@"; }

live_container="$(compose ps -q postgres)"
if [ -z "$live_container" ]; then
  echo "restore-test.sh: the live postgres container is not running" >&2
  exit 1
fi
image="$(docker inspect --format '{{.Config.Image}}' "$live_container")"

name="faircourt-restore-test-$(date -u +%Y%m%d%H%M%S)-$$"
cleanup() {
  docker rm -f "$name" > /dev/null 2>&1 || true
  docker volume rm "$name" > /dev/null 2>&1 || true
}
trap cleanup EXIT

docker volume create "$name" > /dev/null
docker run -d --name "$name" --network none \
  -e POSTGRES_USER=faircourt -e POSTGRES_DB=faircourt \
  -e POSTGRES_PASSWORD="$(head -c 24 /dev/urandom | base64)" \
  -v "$name":/var/lib/postgresql \
  "$image" > /dev/null

# Ready = the image finished its first-start setup and the final server accepts connections.
for _ in $(seq 1 60); do
  if docker logs "$name" 2>&1 | grep -q 'PostgreSQL init process complete' \
      && docker exec "$name" pg_isready --username faircourt --dbname faircourt > /dev/null 2>&1; then
    break
  fi
  sleep 1
done
docker exec "$name" pg_isready --username faircourt --dbname faircourt > /dev/null

# Owners and grants name the per-service roles, which do not exist in the throwaway server: restore the data only.
docker exec -i "$name" pg_restore --username faircourt --dbname faircourt --no-owner --no-privileges --exit-on-error \
  < "$dump"

live_sql() { compose exec -T postgres psql --username faircourt --dbname faircourt -tAc "$1"; }
copy_sql() { docker exec "$name" psql --username faircourt --dbname faircourt -tAc "$1"; }

mapfile -t tables < <(live_sql "SELECT schemaname || '.' || tablename FROM pg_tables
  WHERE schemaname IN ($SCHEMAS) ORDER BY 1")

differences=0
printf '%-40s %10s %10s\n' "table" "live" "restored"
for table in "${tables[@]}"; do
  live="$(live_sql "SELECT count(*) FROM $table")"
  restored="$(copy_sql "SELECT count(*) FROM $table" 2>/dev/null || echo missing)"
  mark=""
  if [ "$live" != "$restored" ]; then
    mark="  DIFFERENT"
    differences=$((differences + 1))
  fi
  printf '%-40s %10s %10s%s\n' "$table" "$live" "$restored" "$mark"
done

if [ "${#tables[@]}" -eq 0 ]; then
  echo "restore-test.sh: no tables found in the live database" >&2
  exit 1
fi
if [ "$differences" -gt 0 ]; then
  echo "restore-test.sh: $differences table(s) differ" >&2
  exit 1
fi
echo "restore-test.sh: OK, ${#tables[@]} tables, equal counts"
