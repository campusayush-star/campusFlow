# Security and privacy

CampusFlow processes children's personal data. It is designed around India's **Digital Personal Data Protection Act, 2023
(DPDP)** principles: purpose limitation, data minimisation, verifiable parental consent for children, security safeguards,
and accountability. This document describes what the software does; legal compliance also depends on how each institution
configures and operates it. Have the institution's counsel review consent wording and retention periods.

## Identity and access
- Passwords: BCrypt (delegating encoder); policy on change/reset: at least 10 characters and three of upper case, lower case, digits, symbols.
- Lockout after 5 wrong passwords for 15 minutes; per-IP and per-account sign-in rate limits (Redis-backed when enabled).
  Failed attempts and lockouts are recorded in the login history.
- Optional TOTP MFA (RFC 6238) per user; the secret is encrypted at rest.
- Access tokens: 15-minute HS256 JWT held in memory by the web app. Refresh tokens: random 48-byte values stored only as
  SHA-256 hashes, one-time use (rotated), httpOnly + SameSite=Strict cookie scoped to `/api/v1/auth`, `Secure` in production.
- Sessions are listed per user and can be revoked; suspending, deactivating or resetting a user revokes all sessions.
- RBAC with data scopes (ALL, CAMPUS, DEPARTMENT, ASSIGNED, OWN, CHILDREN) plus attribute checks (e.g. a parent only sees
  linked children; a teacher only sees assigned sections). **Every protected API checks permissions on the server.**
- Separation of duties: preparer ≠ approver for payroll, expense vouchers and fee concessions.
- Every permission change is versioned with who/when/old/new scope.

## Tenant isolation
Application-level tenant context **and** forced PostgreSQL row-level security on every tenant table, with the app connecting
as a non-superuser. Tested by the backend integration tests and the Playwright tenant-isolation test.

## Data protection
- Field-level AES-256-GCM encryption for sensitive values: employee bank account numbers, student medical notes,
  wellbeing/counselling case details, MFA secrets. Bank numbers are masked in every view except for holders of
  `employee.sensitive.read`.
- Files: size limit, extension allow-list and magic-byte sniffing; stored under tenant-prefixed keys; served through
  short-lived signed URLs, never public buckets.
- Transport: deploy behind HTTPS only (see production checklist). Security headers: `X-Content-Type-Options`,
  `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy`.
- Card numbers, CVV, UPI PINs and banking credentials are never collected or stored; payment happens on the gateway.
- Secrets come from environment variables. Integration settings store only the *name* of the environment variable that holds a
  secret (`secretRef`), never the secret itself. The `prod` profile refuses to start with development secrets or demo mode.

## Consent and children's data
- Admission refuses to create a student unless verifiable guardian consent is confirmed, and stores the consent time on the guardian record together with separate SMS and WhatsApp consents.
- Student photo uploads are refused by the API unless the uploader confirms guardian consent; every photo change is kept in a history with the uploader.
- Notifications respect per-guardian channel consent and opt-outs; suppressed messages are logged as `SUPPRESSED`.
- Automation workflows that message families are **off by default** and must be enabled by the institution.

## Facial recognition policy
- Not bundled and not enabled. `FaceVerificationProvider` is an opt-in extension point for **staff** check-in only.
- It must never be compulsory: geofence, rotating QR and manual check-in always remain available.
- Any provider must require recorded consent, perform liveness checks, and not retain raw images.
- A failed or uncertain match is never treated as absence or misconduct; it routes to manual review.
- Unrelated or stock faces are never attached to real student records. Demo photos are illustrations labelled SAMPLE.

## AI
No AI provider is connected. Institutional data must not be sent to third-party AI services without an authorised
configuration, a data-processing agreement and per-use-case enablement. AI output, when added, is advisory only:
admission, grading, discipline, payroll and attendance decisions remain with authorised people.

## Audit
Audit log of create/update/delete and approvals on sensitive entities (actor, IP, before/after), login history (success and
failure reasons), permission-change history, integration logs, notification delivery log, automation execution log.

## Data subject rights and retention (institution responsibilities)
- Access/correction: student and guardian data is viewable in the family portal; corrections go through the office (audited).
- Erasure/retention: student lifecycle supports withdrawal and alumni states; automated purge after a retention period is
  **not** implemented in v1.0 — define the retention schedule and run deletions as an audited admin process.
- Breach response: keep backups encrypted, restrict `/actuator/*` and database access, rotate secrets, and notify the Data
  Protection Board and affected principals as DPDP requires.

## Reporting a vulnerability
Report privately to the maintainers; do not open a public issue with exploit details.
