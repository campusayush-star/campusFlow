# Production deployment checklist

CampusFlow ships as two stateless containers (`backend`, `frontend`) plus PostgreSQL, Redis, object storage and SMTP.
Any container platform works (Kubernetes, ECS, Cloud Run + Cloud SQL, a VM with Compose). Use managed PostgreSQL,
Redis and S3 where possible.

## Before the first deploy
- [ ] `SPRING_PROFILES_ACTIVE=prod` (refuses dev secrets and demo mode; JSON logs; secure cookies).
- [ ] `CF_DEMO_MODE=false`, `CF_DEMO_SEED=false`. Never copy demo accounts or the demo password into production.
- [ ] Fresh secrets from a secret manager: `CF_JWT_SECRET` (≥ 48 random bytes), `CF_DATA_ENCRYPTION_KEY` (32 random bytes,
      base64; **back it up separately** — losing it makes encrypted fields unreadable), `CF_URL_SIGNING_SECRET`,
      database, Redis, S3, SMTP, Razorpay live keys and webhook secret.
- [ ] PostgreSQL 16+ with TLS, automated backups + point-in-time recovery, the app connecting as a **non-superuser** owner
      (no `BYPASSRLS`). A separate read-only role for reporting if needed.
- [ ] Redis with a password/TLS (`CF_REDIS_ENABLED=true`) so rate limits are shared across instances.
- [ ] Object storage: private S3 bucket, versioning on, encryption at rest, lifecycle rules; `CF_STORAGE_TYPE=s3`.
- [ ] HTTPS everywhere (TLS 1.2+), HSTS at the load balancer. Serve frontend and `/api` on the same origin.
- [ ] Do not expose `/actuator/prometheus`, `/v3/api-docs` or `/swagger-ui.html` publicly (block at ingress or disable springdoc).
- [ ] `CF_CORS_ORIGINS` = your exact public web origin (the browser's `Origin` is forwarded by the `/api` proxy).
- [ ] The load balancer sets `X-Forwarded-For` with the real client IP: sign-in rate limits are per IP (30 / 5 min), so without it
      every user shares the proxy's address. Strip client-supplied `X-Forwarded-For` at the edge.
- [ ] SMTP with SPF/DKIM/DMARC on the sending domain.
- [ ] Payments: complete the Razorpay test-mode acceptance in `INTEGRATIONS.md`, then switch to live keys and a live webhook.
- [ ] Only one backend instance runs the scheduler, or add a distributed lock (see `KNOWN_LIMITATIONS.md`).
- [ ] Resource limits: backend ≥ 1 vCPU / 1 GB (JVM uses 75 % of container memory), frontend 0.5 vCPU / 512 MB.
- [ ] Probes: readiness `/actuator/health/readiness`, liveness `/actuator/health/liveness` (backend); `/login` (frontend).

## Data protection (DPDP)
- [ ] Privacy notice and consent text reviewed by counsel; DPO/grievance officer contact published.
- [ ] Retention schedule defined (students, alumni, applicants, staff, payroll, CCTV if any) and an audited deletion process.
- [ ] Data processing agreements with every processor (hosting, email, SMS, payments).
- [ ] Access review: who holds `employee.sensitive.read`, `student.sensitive.read`, `payroll.approve`, `access.manage`.
- [ ] MFA required for administrators, finance and HR roles.
- [ ] Incident response runbook and breach notification contacts.

## Go-live
- [ ] Migrations run once (`flyway` runs automatically at startup; for zero-downtime use expand/contract migrations).
- [ ] Create the institution via Platform → Onboard, then the first administrator; switch on only the automation workflows
      the institution has approved; configure channels.
- [ ] Import master data (classes, sections, staff, students, fee structures) and spot-check with the institution.
- [ ] Restore drill: restore last night's backup into a staging database and sign in.
- [ ] Monitoring: alerts on 5xx rate, p95 latency, DB connections, failed notifications, failed webhook signatures,
      payment orders stuck in PENDING, disk/storage growth.

## Every release
- [ ] CI green (backend tests, frontend typecheck/unit/build, Playwright).
- [ ] Backup taken before migrating; release notes include any manual steps.
- [ ] Dependency and container image vulnerability scan (e.g. `mvn org.owasp:dependency-check-maven:check`, `npm audit`, Trivy).
