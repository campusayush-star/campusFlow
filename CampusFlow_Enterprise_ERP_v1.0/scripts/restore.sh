#!/usr/bin/env bash
# Restores a backup made by backup.sh into the compose database. DESTRUCTIVE: replaces all data.
#   ./scripts/restore.sh backups/campusflow-YYYYmmddTHHMMSSZ.dump
set -euo pipefail
cd "$(dirname "$0")/.."
FILE="${1:?usage: restore.sh <file.dump>}"
[ -f "$FILE.sha256" ] && sha256sum -c "$FILE.sha256"
set -a; . ./.env; set +a
DB="${DB_NAME:-campusflow}"; APP="${DB_USERNAME:-campusflow}"
read -r -p "This replaces ALL data in database '$DB'. Type the database name to continue: " ok
[ "$ok" = "$DB" ] || { echo "Aborted."; exit 1; }
docker compose stop backend
docker compose exec -T postgres psql -U postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS \"$DB\" WITH (FORCE);" -c "CREATE DATABASE \"$DB\" OWNER \"$APP\";"
docker compose exec -T postgres psql -U postgres -d "$DB" -c "ALTER SCHEMA public OWNER TO \"$APP\";"
docker compose exec -T postgres pg_restore -U postgres -d "$DB" --no-owner --role="$APP" --exit-on-error < "$FILE"
docker compose start backend
echo "Restored $FILE into $DB."
