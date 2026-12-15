#!/usr/bin/env bash
# Logical backup of the CampusFlow database (custom format, compressed) from the compose stack.
#   ./scripts/backup.sh [output-dir]
# Object storage (photos, documents) is backed up separately: mirror the S3 bucket
# (e.g. `mc mirror` or your cloud provider's bucket replication/versioning).
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a
OUT="${1:-backups}"; mkdir -p "$OUT"
FILE="$OUT/campusflow-$(date -u +%Y%m%dT%H%M%SZ).dump"
docker compose exec -T postgres pg_dump -U postgres -d "${DB_NAME:-campusflow}" -Fc --no-owner > "$FILE"
sha256sum "$FILE" > "$FILE.sha256"
echo "Backup written: $FILE ($(du -h "$FILE" | cut -f1)). Store it encrypted and off-site; it contains personal data."
