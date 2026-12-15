#!/bin/bash
# One database role pair per service (Security baseline feature, owner approved 2026-12-10; OD-39, revising AD-12).
#
# Until now every service connected as the single user `faircourt`, so the schema boundary was enforced only by tests.
# From now on each service has two roles:
#   fc_<service>_migrate  owns the service's schema and is the only role that may change it (used by Flyway)
#   fc_<service>_app      may read and write that schema's tables and nothing else (used by the datasource)
# A service that is broken into therefore cannot read another service's schema.
#
# This script is idempotent: it creates what is missing, sets the passwords, moves ownership of existing objects, and
# never drops anything. It runs in two situations:
#   * automatically, when the Postgres volume is created for the first time (the official image runs every file in
#     /docker-entrypoint-initdb.d once, in name order, after 01-create-test-db.sql);
#   * by hand on a database that already exists: `./scripts/db-roles.sh` runs this same file inside the container.
#
# Passwords come from the environment (.env locally). On a server each can instead come from a file named by
# FC_<SERVICE>_<APP|MIGRATE>_PASSWORD_FILE (secret files, Staging deployment design 4).
# The old `faircourt` user keeps all its rights, so the change can be undone by putting the old user name back in
# compose.yaml.
set -euo pipefail

: "${POSTGRES_USER:?POSTGRES_USER is required}"
: "${POSTGRES_DB:?POSTGRES_DB is required}"

SERVICES="auth player playmatch rating"

# Both databases get the same roles: the test database so the integration tests really run under the service roles
# (decision D-6 of the feature design), the main database for the running stack.
DATABASES="${POSTGRES_DB} faircourt_test"

password_for() {
  local service_upper
  service_upper="$(printf '%s' "$1" | tr '[:lower:]' '[:upper:]')"
  local kind_upper
  kind_upper="$(printf '%s' "$2" | tr '[:lower:]' '[:upper:]')"
  local variable="FC_${service_upper}_${kind_upper}_PASSWORD"
  local file_variable="${variable}_FILE"
  # The plain variable wins (local .env). Otherwise <variable>_FILE names a file that holds the password, e.g. a secret
  # file mounted at /run/secrets/ on a server (Staging deployment, design 4); trailing newlines are dropped, as the
  # Postgres image does for POSTGRES_PASSWORD_FILE.
  if [ -n "${!variable:-}" ]; then
    printf '%s' "${!variable}"
  elif [ -n "${!file_variable:-}" ]; then
    if [ ! -r "${!file_variable}" ]; then
      echo "${file_variable} points to ${!file_variable}, which cannot be read" >&2
      exit 1
    fi
    printf '%s' "$(< "${!file_variable}")"
  fi
}

sql_for_database() {
  local database="$1"
  printf '%s\n' "\\set ON_ERROR_STOP on"
  # Nothing should be creatable by just any role.
  printf 'REVOKE ALL ON DATABASE %s FROM PUBLIC;\n' "$database"
  printf 'REVOKE CREATE ON SCHEMA public FROM PUBLIC;\n'

  for service in $SERVICES; do
    local migrate_role="fc_${service}_migrate"
    local app_role="fc_${service}_app"
    local migrate_password app_password
    migrate_password="$(password_for "$service" migrate)"
    app_password="$(password_for "$service" app)"

    if [ -z "$migrate_password" ] || [ -z "$app_password" ]; then
      echo "FC_${service}_MIGRATE_PASSWORD and FC_${service}_APP_PASSWORD (or their *_FILE variants) must be set" >&2
      exit 1
    fi

    cat <<SQL
DO \$\$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${migrate_role}') THEN
    CREATE ROLE ${migrate_role} LOGIN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${app_role}') THEN
    CREATE ROLE ${app_role} LOGIN;
  END IF;
END
\$\$;

ALTER ROLE ${migrate_role} WITH PASSWORD '${migrate_password}';
ALTER ROLE ${app_role} WITH PASSWORD '${app_password}';

-- The schema is created here, owned by the migrate role, so the migrate role needs no right to create schemas
-- (earlier versions of this script granted CREATE ON DATABASE; it is taken back here on databases that have it).
REVOKE CREATE ON DATABASE ${database} FROM ${migrate_role};
CREATE SCHEMA IF NOT EXISTS ${service} AUTHORIZATION ${migrate_role};
-- CONNECT was taken from PUBLIC above, so both roles need it explicitly.
GRANT CONNECT ON DATABASE ${database} TO ${migrate_role}, ${app_role};

DO \$\$
DECLARE
  object_name text;
BEGIN
  IF true THEN
    EXECUTE 'ALTER SCHEMA ${service} OWNER TO ${migrate_role}';

    FOR object_name IN
      SELECT quote_ident(tablename) FROM pg_tables WHERE schemaname = '${service}'
    LOOP
      EXECUTE 'ALTER TABLE ${service}.' || object_name || ' OWNER TO ${migrate_role}';
    END LOOP;

    FOR object_name IN
      SELECT quote_ident(sequencename) FROM pg_sequences WHERE schemaname = '${service}'
    LOOP
      EXECUTE 'ALTER SEQUENCE ${service}.' || object_name || ' OWNER TO ${migrate_role}';
    END LOOP;

    FOR object_name IN
      SELECT quote_ident(viewname) FROM pg_views WHERE schemaname = '${service}'
    LOOP
      EXECUTE 'ALTER VIEW ${service}.' || object_name || ' OWNER TO ${migrate_role}';
    END LOOP;

    -- The application role may use the schema and work with the rows, but may not change the schema itself.
    EXECUTE 'GRANT USAGE ON SCHEMA ${service} TO ${app_role}';
    EXECUTE 'GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA ${service} TO ${app_role}';
    EXECUTE 'GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA ${service} TO ${app_role}';
  END IF;
END
\$\$;

-- Objects created later by Flyway (which runs as the migrate role) give the application role the same rights
-- automatically, in this service's schema only. Earlier versions set these defaults for every schema; that wider
-- default is revoked here. The integration tests empty the schema (Flyway clean) but do not drop it, because the
-- schema now exists before Flyway runs, so these schema-bound defaults survive.
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrate_role} REVOKE USAGE ON SCHEMAS FROM ${app_role};
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrate_role} REVOKE SELECT, INSERT, UPDATE, DELETE ON TABLES FROM ${app_role};
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrate_role} REVOKE USAGE, SELECT ON SEQUENCES FROM ${app_role};
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrate_role} IN SCHEMA ${service}
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app_role};
ALTER DEFAULT PRIVILEGES FOR ROLE ${migrate_role} IN SCHEMA ${service}
  GRANT USAGE, SELECT ON SEQUENCES TO ${app_role};
SQL

  # Consent records are append-only for the application role (Public signup review, owner 2026-12-15; auth V5). The
  # blanket grant above would give UPDATE and DELETE back, so the revoke is repeated here (idempotent).
  if [ "$service" = "auth" ]; then
    cat <<SQL
DO \$\$
BEGIN
  IF to_regclass('auth.consent_record') IS NOT NULL THEN
    REVOKE UPDATE, DELETE ON auth.consent_record FROM ${app_role};
  END IF;
END
\$\$;
SQL
  fi
  done
}

for database in $DATABASES; do
  if ! psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres -tAc \
      "SELECT 1 FROM pg_database WHERE datname = '${database}'" | grep -q 1; then
    echo "Database ${database} does not exist yet, skipping it."
    continue
  fi
  echo "Creating service roles in ${database}"
  sql_for_database "$database" | psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$database"
done

echo "Service roles ready."
