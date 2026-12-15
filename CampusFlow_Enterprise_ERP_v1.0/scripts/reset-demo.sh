#!/usr/bin/env bash
# Wipes and re-seeds ALL demo institutions. Works only when CF_DEMO_MODE=true (never in production).
#   ./scripts/reset-demo.sh [backend-url]
set -euo pipefail
URL="${1:-http://localhost:8080}"
PW="${DEMO_PASSWORD:-CampusFlow@Demo1}"
TOKEN=$(curl -sf -H 'Content-Type: application/json' -d "{\"email\":\"platform@campusflow.test\",\"password\":\"$PW\"}" \
  "$URL/api/v1/auth/login" | python3 -c 'import sys,json; print(json.load(sys.stdin)["accessToken"])')
curl -sf -X POST -H "Authorization: Bearer $TOKEN" "$URL/api/v1/demo/reset"
echo
echo "Demo data reset. Sign in again with the demo accounts (docs/DEMO_CREDENTIALS.md)."
