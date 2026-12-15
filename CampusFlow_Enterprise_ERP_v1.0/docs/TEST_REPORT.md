# Test report — v1.0.0 (15 Dec 2026)

Every result below was produced by actually running the command in the development environment
(Linux, Java 21.0, Maven 3.9.11, Node 22, PostgreSQL 16 locally / 17 in containers, Chrome for Playwright).
Nothing listed as passing was skipped or assumed.

| Suite | Command | Result |
|---|---|---|
| Backend build + all tests | `cd backend && mvn -B verify` | **BUILD SUCCESS — 26 tests, 0 failures, 0 errors, 0 skipped** |
| Backend unit tests | (part of the above) | 18 passed: late fines (4), payroll calculation (4), grading (2), automation conditions (3), templates (2), TOTP RFC 6238 vectors (3) |
| Backend integration tests | `CampusFlowIntegrationTest` (Testcontainers PostgreSQL 17, non-superuser role, Flyway + demo seed) | 8 passed: 401 without/with bad token; account lockout after 5 wrong passwords; tenant isolation (other institution's student → 404, absent from lists); server-side permission refusal (teacher → payroll/access 403); parent limited to own children; payment settles once, duplicate confirmation is a no-op, superseded order cannot be paid, outstanding becomes 0; payroll separation of duties, approval by another person, lock, no recalculation after lock, no future-month run; audit trail written |
| Frontend type check | `npm run typecheck` | passed (0 errors) |
| Frontend unit tests | `npm test` (Vitest) | 9 passed: money/lakh-crore formatting, status tones, permission-driven navigation, route matching, portal home pages, API client query strings, bearer header and problem-detail errors |
| Frontend production build | `npm run build` (Next.js 16.5.1) | passed, all routes compiled |
| E2E, local servers | `npx playwright test` against `node .next/standalone/server.js` + backend jar | **20 / 20 passed** (2.9 min) |
| E2E, Docker Compose stack | `E2E_BASE_URL=http://localhost:53000 npx playwright test` against a fresh `docker compose up` (new volumes, migrations from empty, seed) | 19 / 20 on the first run; the failure was a race in the attendance test itself (it read the class picker before today's timetable loaded and chose a register already submitted by the demo seed). Test fixed; journeys rerun **5 / 5 passed** on the Docker stack and 5 / 5 locally |
| Backup and restore | `./scripts/backup.sh` then `./scripts/restore.sh <dump>` on the Docker stack | passed: 1.3 MB dump with checksum; restore recreated the database owned by the app role with forced RLS intact; backend restarted and sign-in worked on the restored data |

## What the Playwright suite covers
- **Navigation, 15 roles** (admin, principal, HOD, teacher, accountant, HR, librarian, transport, warden, exam controller,
  admissions, staff, driver, student, parent): signs in, opens every page in that role's navigation, fails on any error state,
  uncaught page error or console error.
- **Live attendance**: teacher opens a class with photos, marks all present, taps a student to absent, live strength updates,
  submits, sees the submitted state.
- **Online fee payment**: parent selects a fee line, opens checkout with a 5-minute expiry and UPI QR, simulates a successful
  sandbox payment, sees "Payment verified", opens the receipt marked sandbox.
- **Permissions**: a teacher has no Payroll in the menu; typing `/payroll` shows "You do not have access"; the API refuses.
- **Maker-checker**: the accountant who raises a voucher has no approve action for it.
- **Tenant isolation through the API**: SVPS admin reads an SVPS student (200), Kaveri admin gets 404, anonymous gets 401.

## Bugs found by these tests and fixed in this release
- Failed sign-ins were not counted: the failure counter, lockout and login-history row were written inside the transaction that
  the refusal rolled back, so accounts never locked. Fixed (refusal now thrown after commit, also for MFA failures).
- The sign-in page's demo-account prefill could overwrite an email the user had already typed.
- The demo account picker hid `teacher@…` accounts (SQL `LIKE 'teacher_%'` treats `_` as a wildcard).
- Payroll page showed a loading skeleton forever on 403; now a clear access message and a route guard.
- Home-page notices ignored the notice audience (a staff notice could show to parents).
- `.env` values with spaces broke the shell scripts that read `.env` (now quoted).
- The Docker stack refused browser sign-ins with 403 because CORS was fixed to port 3000; the allowed origin now follows
  `FRONTEND_PORT`.
- Student photo upload now requires guardian-consent confirmation on the server, not only in the UI.

## Not tested / not executed
- Real Razorpay (no keys in this environment), real SMS/WhatsApp/push/Zoho (mock adapters only), SSO (not implemented).
- The **build stages** of the two Dockerfiles (Maven/npm downloads inside `docker build` had no registry access here).
  The runtime stages were built from the locally compiled jar and Next.js standalone output, and that Compose stack is what
  the Docker E2E run above used. The CI workflow builds the images from source.
- GitHub Actions workflow was written but not executed (no repository/CI runner in this environment).
- Load/performance tests, accessibility audit with assistive technology, cross-browser runs (only Chrome was used),
  mobile devices (responsive CSS verified only in desktop Chrome).
