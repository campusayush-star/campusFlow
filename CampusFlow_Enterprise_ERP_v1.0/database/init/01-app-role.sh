#!/bin/sh
# Runs once when the PostgreSQL volume is first created (docker-entrypoint-initdb.d).
# The application connects as a NON-superuser that owns the schema: PostgreSQL superusers bypass
# row-level security, and CampusFlow relies on RLS for tenant isolation.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<SQL
CREATE ROLE ${APP_DB_USER} LOGIN PASSWORD '${APP_DB_PASSWORD}' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE DATABASE ${APP_DB_NAME} OWNER ${APP_DB_USER};
SQL
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "${APP_DB_NAME}" -c "ALTER SCHEMA public OWNER TO ${APP_DB_USER};"
