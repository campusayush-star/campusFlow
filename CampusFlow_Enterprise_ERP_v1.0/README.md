# CampusFlow — Enterprise Education ERP, CRM, HRMS & Automation Platform

**Version 1.0.0** · multi-tenant SaaS for schools, colleges and coaching institutes with multiple campuses.

One platform for administrators, principals, HODs, teachers, staff, drivers, accountants, HR, librarians, transport and hostel
managers, exam controllers, admission counsellors, students and parents: student information, admissions CRM, live attendance
with photos, timetable, syllabus and assignments, exams and report cards, fees with online payment, finance, HRMS and payroll
with maker-checker approval, hostel/transport/library/activities, notices and an Automation Studio — with permissions enforced
on the server and tenant isolation enforced again in the database.

![stack](https://img.shields.io/badge/stack-Spring%20Boot%204%20%C2%B7%20Next.js%2016%20%C2%B7%20PostgreSQL%2017-762D45)

## Quick start (Docker)

```bash
cp .env.example .env            # replace the CHANGE_ME values
docker compose up -d --build --wait
```
Open **http://localhost:3000** and sign in with a demo account, e.g. `admin@sunrise.test` / `CampusFlow@Demo1`
(full list: [docs/DEMO_CREDENTIALS.md](docs/DEMO_CREDENTIALS.md)). Email lands in Mailpit at http://localhost:8025.
Running from source, tests and troubleshooting: [docs/INSTALLATION.md](docs/INSTALLATION.md).

## What is in v1.0

| Area | Highlights |
|---|---|
| Access Control Centre | Editable permission matrix with data scopes, custom roles, RBAC + attribute checks, separation of duties, MFA (TOTP), sessions, login history, suspension/reactivation/deactivation, password reset, permission change history, audit log |
| Students (SIS) & admissions | Admission with DPDP guardian consent, profiles, guardians, documents, photos with consent and history, lifecycle, early-warning list; admissions pipeline (kanban + funnel) |
| Academics & teaching | Classes, sections, subjects, teaching assignments, timetable; live photo roster attendance with live strength, corrections with reason; syllabus coverage, lesson plans, materials, assignments with rubric, submissions and evaluation |
| Exams | Scheduling, marks entry (draft/submit), approval, publishing, analysis, merit lists, printable report cards |
| Student & parent portals | Home, attendance, results, assignments, fees and payments, services and requests; multi-child switcher |
| Fees & payments | Structures, allocation, concessions (maker-checker), late-fine policies, defaulters, counter payments, online payment (Sandbox or Razorpay) with 5-minute orders, signature-verified settlement, duplicate prevention, receipts, ledger |
| Finance | Expense vouchers (maker-checker), budgets, cash book, other income, statements |
| HRMS & payroll | Employee directory and profiles (masked bank data), staff check-in by geofence / rotating QR / manual, leave, recruitment; payroll runs prepare → calculate → submit → approve → lock, payslips, reimbursements, bank-transfer file (never auto-transfer) |
| Campus operations | Hostel, transport, library, activities, facilities and maintenance, support cases, wellbeing (restricted, encrypted) |
| Communication & automation | Notices, calendar, in-app notifications, delivery log with retry; Automation Studio (Trigger → Conditions → Actions → Delivery → Logs) with workflows that are **off until the institution enables them** |
| Admin command centre | Configurable widgets on live data, campus/date filters |
| Reports | Report library with filters, CSV/Excel export, print/PDF |
| Integrations Centre | Honest status per provider: Razorpay and SMTP live-capable, SMS/WhatsApp/push/Zoho mock adapters, SSO not yet available |
| Platform | Tenant onboarding, plans, suspension, demo reset |

## Repository layout

```
backend/            Spring Boot 4 (Java 21) modular monolith, Flyway migrations, tests
frontend/           Next.js 16 / React 19 / TypeScript / Tailwind 4 web app, Vitest + Playwright tests
database/           DB init (non-superuser app role), reference schema.sql
infrastructure/     Prometheus, OpenTelemetry collector, Grafana provisioning
scripts/            dev.sh, reset-demo.sh, backup.sh, restore.sh, doc generators
docs/               Architecture, API, ER diagrams, data dictionary, security, integrations, operations
.github/workflows/  CI: backend tests, frontend checks/build, full-stack E2E
docker-compose.yml  Local/demo stack · .env.example  configuration template
```

## Documentation

| Document | |
|---|---|
| [Installation & local run](docs/INSTALLATION.md) | Docker, from source, tests, backup/restore, troubleshooting |
| [Architecture](docs/ARCHITECTURE.md) | Modules, tenancy and RLS, authorisation, payment/automation/payroll flows, versions |
| [API reference](docs/api/API_REFERENCE.md) · [openapi.json](docs/api/openapi.json) | 225 operations; Swagger UI at `/swagger-ui.html` |
| [ER diagrams](docs/database/ER_DIAGRAM.md) · [Data dictionary](docs/database/DATA_DICTIONARY.md) | 111 tables, generated from the migrated schema |
| [Security & privacy (DPDP)](docs/SECURITY_AND_PRIVACY.md) | Access control, encryption, consent, face-verification and AI policy |
| [Integrations setup](docs/INTEGRATIONS.md) | Razorpay, SMTP, SMS/WhatsApp/push adapters, Zoho, SSO |
| [Demo credentials](docs/DEMO_CREDENTIALS.md) | 29 demo accounts across 3 institutions + walkthroughs |
| [Test report](docs/TEST_REPORT.md) | What was run and the actual results |
| [Known limitations](docs/KNOWN_LIMITATIONS.md) | What is mock, missing or untested |
| [Production checklist](docs/PRODUCTION_CHECKLIST.md) | Deploy, secrets, DPDP, go-live, every release |
| [Design system](docs/DESIGN_SYSTEM.md) · [Upgrades](docs/UPGRADES.md) | Tokens from the reference design; pinned versions and upgrade procedure |

## Ground rules baked into the code
- Permissions are checked by the API for every protected call; the UI only hides what the API would refuse.
- Each institution's data is isolated by tenant context **and** PostgreSQL row-level security.
- No card, CVV, UPI PIN or bank credential is ever stored; fees are posted only after a verified payment.
- Salary is never transferred automatically; payroll needs an independent approver and is locked after approval.
- Messages are sent only through workflows and channels an institution has switched on, respecting consent.
- Facial verification is optional, not bundled, and a failed match never marks anyone absent.
- No institutional data goes to an AI provider without an authorised configuration.
- Demo data is fictional and labelled; the production profile refuses demo mode and development secrets.

## Licence
Proprietary — see [LICENSE](LICENSE).
