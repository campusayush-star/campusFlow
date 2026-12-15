#!/usr/bin/env bash
# Local development: PostgreSQL, Redis and Mailpit run in Docker; backend and frontend run from source
# (frontend with hot reload). Ctrl+C stops both apps; `docker compose stop` stops the infrastructure.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f .env ] || { cp .env.example .env; echo "Created .env from .env.example. Edit the CHANGE_ME values, then rerun."; exit 1; }
set -a; . ./.env; set +a
docker compose up -d --wait postgres redis mailpit
export DB_URL="jdbc:postgresql://localhost:${POSTGRES_PORT:-5432}/${DB_NAME:-campusflow}" \
       CF_REDIS_ENABLED=true REDIS_HOST=localhost REDIS_PORT="${REDIS_PORT_PUBLISHED:-6379}" \
       CF_STORAGE_TYPE=local CF_STORAGE_DIR=./data/uploads SMTP_HOST=localhost SMTP_PORT="${SMTP_PORT_PUBLISHED:-1025}"
(cd backend && mvn -q spring-boot:run) &
BACK=$!
trap 'kill $BACK 2>/dev/null || true' EXIT
echo "Waiting for the backend on :8080 ..."
until curl -sf http://localhost:8080/actuator/health/readiness >/dev/null; do sleep 3; done
cd frontend && npm ci --no-audit --no-fund && BACKEND_URL=http://localhost:8080 npm run dev
