#!/usr/bin/env bash
# Database dump of the staging stack (Staging deployment feature, design 5.6).
#
#   backup.sh nightly              # systemd timer / cron at 03:00 Vietnam time (RUNBOOK.md)
#   backup.sh pre-deploy <sha>     # called by deploy.sh before every deploy
#   backup.sh manual               # by hand; manual dumps are never pruned
#
# Writes /var/backups/faircourt/<UTC time>-<reason>[-<sha>].dump (pg_dump custom format, whole database, mode 0600),
# then keeps the newest 14 nightly and the newest 10 pre-deploy dumps and deletes older ones of those two kinds only
# (deleting old dumps was approved with the design). Restore check: restore-test.sh.
set -euo pipefail

FAIRCOURT_DIR="${FAIRCOURT_DIR:-/opt/faircourt}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/faircourt}"
KEEP_NIGHTLY=14
KEEP_PRE_DEPLOY=10

reason="${1-}"
sha="${2-}"
case "$reason" in
  nightly | manual)
    sha=""
    ;;
  pre-deploy)
    if ! [[ "$sha" =~ ^[0-9a-f]{40}$ ]]; then
      echo "backup.sh: pre-deploy needs the commit SHA as second argument" >&2
      exit 2
    fi
    ;;
  *)
    echo "usage: backup.sh nightly | manual | pre-deploy <sha>" >&2
    exit 2
    ;;
esac

cd "$FAIRCOURT_DIR"
umask 077
mkdir -p "$BACKUP_DIR"

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
file="$BACKUP_DIR/${stamp}-${reason}${sha:+-$sha}.dump"
partial="$file.partial"

# Inside the Postgres container, as the database superuser over the local socket (no password needed there).
if ! docker compose --project-directory "$FAIRCOURT_DIR" exec -T postgres \
    pg_dump --username faircourt --dbname faircourt --format custom > "$partial"; then
  rm -f "$partial"
  echo "backup.sh: pg_dump failed, no dump written" >&2
  exit 1
fi
if [ ! -s "$partial" ]; then
  rm -f "$partial"
  echo "backup.sh: pg_dump wrote nothing" >&2
  exit 1
fi
chmod 0600 "$partial"
mv "$partial" "$file"
echo "backup.sh: wrote $file ($(du -h "$file" | cut -f1))"

# Pruning. File names start with the UTC time, so name order is age order (oldest first).
prune() {
  local pattern="$1" keep="$2"
  local files=()
  mapfile -t files < <(find "$BACKUP_DIR" -maxdepth 1 -type f -name "$pattern" -printf '%f\n' | sort)
  local excess=$(( ${#files[@]} - keep ))
  local i
  for (( i = 0; i < excess; i++ )); do
    rm -f -- "$BACKUP_DIR/${files[$i]}"
    echo "backup.sh: pruned ${files[$i]}"
  done
}
prune '*-nightly.dump' "$KEEP_NIGHTLY"
prune '*-pre-deploy-*.dump' "$KEEP_PRE_DEPLOY"
