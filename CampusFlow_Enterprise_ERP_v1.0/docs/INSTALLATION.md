# Installation and local run

## Option A — everything in Docker (recommended for a demo)

Requirements: Docker Engine 24+ with Compose v2, 4 GB RAM free.

```bash
git clone <your-repo-url> campusflow && cd campusflow
cp .env.example .env          # edit every CHANGE_ME value
docker compose up -d --build --wait
```

| URL | What |
|---|---|
| http://localhost:3000 | CampusFlow (sign in with any account in `docs/DEMO_CREDENTIALS.md`) |
| http://localhost:8080/swagger-ui.html | API explorer |
| http://localhost:8025 | Mailpit (all outgoing email in development) |

First start runs the Flyway migrations and seeds the three demo institutions (about 10 s). Ports are configurable in `.env`
(`FRONTEND_PORT`, `BACKEND_PORT`, `POSTGRES_PORT`, `REDIS_PORT_PUBLISHED`, `SMTP_PORT_PUBLISHED`, `MAILPIT_UI_PORT`).

Optional profiles:
- `docker compose --profile s3 up -d` adds MinIO; then set `CF_STORAGE_TYPE=s3` and `S3_ENDPOINT=http://minio:9000`.
- `docker compose --profile observability up -d` adds an OpenTelemetry collector, Prometheus (http://localhost:9090) and
  Grafana (http://localhost:3001). Set `CF_TRACING_EXPORT=true` to send traces.

## Option B — run the apps from source

Requirements: Java 21, Maven 3.9+, Node 22 + npm 10, Docker (for PostgreSQL/Redis/Mailpit) or your own PostgreSQL 16+.

```bash
docker compose up -d --wait postgres redis mailpit
# backend (terminal 1)
cd backend
DB_URL=jdbc:postgresql://localhost:5432/campusflow DB_USERNAME=campusflow DB_PASSWORD=<DB_PASSWORD from .env> \
CF_REDIS_ENABLED=true REDIS_PASSWORD=<REDIS_PASSWORD> mvn spring-boot:run
# frontend (terminal 2)
cd frontend && npm ci && BACKEND_URL=http://localhost:8080 npm run dev
```
`./scripts/dev.sh` does the same in one step.

Using your own PostgreSQL: create a **non-superuser** role that owns an empty database and its `public` schema
(see `database/init/01-app-role.sh`). Do not connect as `postgres`: superusers bypass row-level security.

## Tests

```bash
cd backend && mvn verify                   # unit + integration tests (Testcontainers needs Docker;
                                           #  or set CF_TEST_JDBC_URL to an empty database owned by a non-superuser)
cd frontend && npm run typecheck && npm test && npm run build
cd frontend && npx playwright install chromium && npx playwright test     # needs the stack running on :3000
#   E2E_BASE_URL=http://host:port to target another URL, PW_CHROME=/path/to/chrome to use an installed Chrome
```

## Demo data
- Reset: `./scripts/reset-demo.sh` (or Platform → Reset demo data). Only works when `CF_DEMO_MODE=true`.
- Sign-in attempts are rate-limited; after many test runs, wait 5 minutes or `docker compose exec redis redis-cli -a $REDIS_PASSWORD FLUSHDB`.

## Backup and restore
```bash
./scripts/backup.sh                 # writes backups/campusflow-<UTC timestamp>.dump + .sha256
./scripts/restore.sh backups/campusflow-20261215T103000Z.dump    # destructive; asks for confirmation
```
Back up object storage separately (the `uploads` volume, or bucket versioning/replication for S3).

## Troubleshooting
| Symptom | Fix |
|---|---|
| Backend exits with "Refusing to start the prod profile with development settings" | You set `SPRING_PROFILES_ACTIVE=prod`; replace every dev-only secret and set `CF_DEMO_MODE=false` |
| Sign-in says "Too many sign-in attempts" | Rate limit; wait 5 minutes (see above) |
| Every list is empty when querying the DB directly | Expected: RLS. Run `SET app.tenant_id = '<institution uuid>';` first (or `'*'` as a maintenance user) |
| `docker compose` complains a variable is missing | Copy `.env.example` to `.env` and fill it |
