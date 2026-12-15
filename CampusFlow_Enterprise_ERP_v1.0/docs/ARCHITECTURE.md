# Architecture

CampusFlow is a **modular monolith**: one Spring Boot service and one Next.js web app over one PostgreSQL database.
Modules are Java packages with their own controller, service and SQL, talking to each other through services and
in-process domain events. This keeps transactions simple (a fee payment, its ledger entries, receipt and audit row
commit together) while leaving clear seams to split a module out later.

```mermaid
flowchart LR
  subgraph Browser
    UI[Next.js web app<br/>React 19 · TanStack Query · RHF + Zod · ECharts]
  end
  UI -- "/api/* (same origin)" --> PX[Next.js route handler<br/>proxy to BACKEND_URL]
  PX --> API[Spring Boot 4 backend<br/>Spring Security 7 · JWT]
  API --> PG[(PostgreSQL 17<br/>Flyway · row-level security)]
  API --> RD[(Redis<br/>rate limits)]
  API --> OS[(Object storage<br/>local volume or S3)]
  API --> SMTP[SMTP]
  API -. mock .-> MSG[SMS / WhatsApp / Push senders]
  API --> PAY[Payment gateway<br/>Sandbox or Razorpay]
  PAY -- signed webhooks --> API
  API --> OTEL[OTLP traces · Prometheus metrics]
```

## Repository layout

| Path | Contents |
|---|---|
| `backend/` | Spring Boot service (`com.campusflow.*`), Flyway migrations in `src/main/resources/db/migration`, tests |
| `frontend/` | Next.js App Router app (`src/app`), shared UI (`src/components`), client libs (`src/lib`), Playwright E2E (`e2e/`) |
| `database/` | Container init (non-superuser app role), reference `schema.sql`, notes |
| `infrastructure/` | Prometheus, OpenTelemetry collector, Grafana provisioning |
| `scripts/` | dev, demo reset, backup/restore, documentation generators |
| `docs/` | This documentation, OpenAPI export, ER diagrams, data dictionary |
| `.github/workflows/` | CI: backend build + tests, frontend typecheck/unit/build, full-stack Playwright |

## Backend modules

| Package | Responsibility |
|---|---|
| `common` | Tenancy context, security (JWT, TOTP, rate limiting, permission checks), field encryption, storage, problem-detail errors, JSON, events |
| `auth` | Sign-in, lockout, MFA, refresh-token rotation, sessions, password reset/change |
| `access` | Roles, permission matrix with data scopes, user lifecycle (suspend, deactivate, reset), separation-of-duty rules, permission history |
| `institution` | Tenants, campuses, departments, academic years, settings; platform onboarding and plans |
| `student` | Student information system: admission, profile, guardians, documents, photos with consent, lifecycle, history |
| `academic` | Classes, sections, subjects, teaching assignments, timetable |
| `attendance` | Live class attendance, corrections with reason, reports, low-attendance lists |
| `learning` | Syllabus, lesson plans, materials, assignments, submissions, evaluation |
| `examination` | Exams, papers, marks entry, approval, publishing, report cards, analysis |
| `fees` | Fee structures, allocation, concessions (maker-checker), late fines, payments, receipts, ledger |
| `finance` | Expense vouchers (maker-checker), budgets, cash book, other income, statements |
| `hrms` | Employees, staff attendance (geofence / rotating QR / manual), leave, recruitment |
| `payroll` | Runs (prepare → calculate → submit → approve → lock), payslips, reimbursements, bank export |
| `operations` | Hostel, transport, library, activities, facilities, support cases, wellbeing |
| `communication` | Notices, calendar, notification outbox, channel senders, delivery log |
| `automation` | Workflow catalogue, event-driven engine, scheduler, conditions, templates, executions |
| `dashboard` | Admin command centre widgets and per-user home pages |
| `reports` | Report library, CSV/XLSX export |
| `integration` | Integrations Centre: connection records, secret references, tests, logs, mappings |
| `ai` | AI-ready layer (provider interface, policy) and rule-based early-warning indicators |
| `audit` | Audit log, login history, permission-change history |
| `demo` | Demo institutions, seeding and reset (only when demo mode is on) |

## Multi-tenancy and isolation (defence in depth)

1. **Token**: a signed (HS256) 15-minute JWT carries the user id, institution, roles and permission:scope pairs. The refresh
   endpoint re-reads them from the database (`PrincipalLoader`) and rotates the one-time refresh token, so a suspension,
   deactivation or permission change takes effect at the next refresh, at most one access-token lifetime later;
   suspending a user also revokes their sessions.
2. **Application**: `TenantContext` is set from the authenticated user; every query runs in a transaction that first executes
   `set_config('app.tenant_id', <institution>, true)`.
3. **Database**: every tenant table has `institution_id` and a **forced row-level-security policy** (`V9__row_level_security.sql`).
   The app connects as a **non-superuser** (superusers bypass RLS). A missing tenant filter in a query therefore returns
   nothing rather than another institution's data. Platform jobs use an explicit, audited system context.
4. **Scope**: within a tenant, `StudentAccess`/scope filters narrow rows to the caller's data scope (ALL, CAMPUS, DEPARTMENT,
   ASSIGNED sections, OWN, CHILDREN). Records outside scope answer `404`.

## Authorisation

Permissions are codes such as `fees.collect` or `payroll.approve`, granted to roles with a **scope**. Roles start from
templates (Institution Admin, Principal, HOD, Teacher, Accountant, HR Manager, Librarian, Transport Manager, Hostel Warden,
Exam Controller, Admission Counsellor, Staff, Driver, Student, Parent) and are editable in the Access Control Centre.
Every protected endpoint calls `Auth.require(...)`/scope filters on the server; hiding a button in the UI is only cosmetic.
Separation of duties is enforced in services: the preparer/submitter of a payroll run, expense voucher or concession cannot approve it.

## Key flows

### Online fee payment
```mermaid
sequenceDiagram
  participant P as Parent (browser)
  participant B as Backend
  participant G as Gateway (Sandbox/Razorpay)
  P->>B: POST /payments/orders {studentId, lineIds}
  B->>B: validate lines belong to caller's child, amounts outstanding; expire older open orders
  B->>G: create order (amount from server, never from client)
  B-->>P: order + UPI QR, expires in 5 min
  P->>G: pay (checkout / UPI app)
  G-->>B: signed webhook (payment.captured / order.paid)
  B->>B: verify HMAC, de-duplicate event id, lock order row
  B->>B: allocate to fee lines, ledger entries, receipt number, audit, domain event
  P->>B: poll order → PAID → receipt
```
Nothing is written to the ledger until the payment is verified. A second confirmation for the same order is a no-op
(`already-paid`); a superseded or expired order can never be settled. No card, UPI PIN or bank credential touches CampusFlow.

### Automation
Domain events (attendance submitted, payment received, exam published, leave decided...) and a scheduler (fine runs,
reminders, staff not checked in) feed the **Automation Engine**: Trigger → Conditions → Actions → Delivery → Logs.
Workflows ship **disabled**; an institution must switch each one on. Each execution is de-duplicated by
`(workflow, event key)`, recipients are resolved (guardians, class teacher, staff), templates rendered, and messages put on the
**notification outbox**. The dispatcher honours consent, channel enablement, quiet hours and retries with back-off.

### Payroll
`DRAFT → CALCULATED → SUBMITTED → APPROVED → LOCKED`. Calculation uses salary structures, attendance and approved leave
(loss-of-pay), statutory deductions (PF, ESI, professional tax slabs) and approved reimbursements; exceptions (unmarked days)
are listed for review. Approval requires `payroll.approve` and a different person from the preparer. Locked runs are immutable;
payslips are published and a bank-transfer CSV is produced. Salary is never transferred by the system.

## Frontend

- App Router with an authenticated shell (`components/shell.tsx`): top navigation, section sidebar, global search,
  notifications, right rail. Navigation is computed from the user's permissions (`lib/nav.ts`), and a route guard shows
  "You do not have access" for pages outside it; the API refuses regardless.
- Data: TanStack Query hooks (`lib/query.ts`) over a small fetch client (`lib/api.ts`) that refreshes the access token once on 401.
  The access token lives in memory; the refresh token is an httpOnly, SameSite cookie scoped to `/api/v1/auth`.
- Forms: React Hook Form + Zod. Charts: Apache ECharts. Styling: Tailwind CSS v4 plus the CampusFlow design tokens
  extracted from the reference design (`app/globals.css`, see `DESIGN_SYSTEM.md`).

## Observability

- Structured logs (`LOG_FORMAT=ecs`) with the tenant id in the MDC; secrets and passwords are never logged.
- Micrometer metrics at `/actuator/prometheus` (restrict at the ingress), health/readiness probes at `/actuator/health/*`.
- OpenTelemetry tracing via OTLP when `CF_TRACING_EXPORT=true`; a collector config is in `infrastructure/observability`.

## Versions (pinned)

| Layer | Version |
|---|---|
| Java / Spring Boot / Spring Security | 21 / 4.2.0 / 7 |
| PostgreSQL / Flyway | 17 (16 also tested) / Spring Boot managed |
| springdoc-openapi / AWS SDK v2 / Testcontainers | 3.3.0 / 2.61.0 / 2.0.5 |
| Node / Next.js / React / TypeScript | 22 / 16.5.1 / 19.3.1 / 5.9.3 |
| Tailwind CSS / TanStack Query / React Hook Form / Zod / ECharts | 4.3.5 / 5.108.7 / 7.93.0 / 4.6.7 / 6.1.0 |
| Vitest / Playwright | 5.1.2 / 1.66.0 |

See `UPGRADES.md` for the upgrade procedure.
