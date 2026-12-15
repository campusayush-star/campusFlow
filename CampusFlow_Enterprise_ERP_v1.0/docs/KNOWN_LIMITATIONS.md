# Known limitations (v1.0.0)

This list is deliberately candid. Items marked **mock** have a working adapter interface, configuration screen,
logs and tests against a simulator, but do **not** talk to the real service.

## Integrations
- **SMS, WhatsApp and push notifications: mock senders.** Messages are rendered, consent/quiet-hour checked, queued,
  "delivered" to a log line and shown in the delivery log. No provider (MSG91, Twilio, Gupshup, WhatsApp Cloud API, FCM)
  is wired. Implement `communication/ChannelSender` for the provider you choose.
- **Zoho CRM / People / Books / Analytics: mock adapters.** "Sync now" for Zoho CRM writes `MOCK-` mapping ids so the mapping,
  log and retry flow can be exercised. No OAuth flow or API calls to Zoho exist yet.
- **Google Workspace and Microsoft Entra SSO: not implemented.** Shown as "not available" in the Integrations Centre.
  Sign-in is email + password with optional TOTP MFA.
- **Razorpay: implemented but not exercised against Razorpay.** Order creation (Orders API), checkout signature verification
  and webhook signature verification (`payment.captured`, `order.paid`, `payment.failed`) are coded to Razorpay's documented
  contract. All automated tests use the built-in **sandbox** gateway; no test has run with Razorpay test keys.
  Run the checklist in `docs/INTEGRATIONS.md` with `rzp_test_` keys before going live.
- **SMTP email: real.** Verified only against Mailpit locally.

## Features
- **Facial verification: architecture only.** `hrms/FaceVerificationProvider` defines the contract (opt-in, consent, liveness,
  no raw-image retention). No provider is bundled, the option is disabled, and a failed match can never mark anyone absent.
  Student photos are shown to teachers only to help them recognise students; attendance is always marked by a person.
- **PDF output uses the browser's print-to-PDF** for receipts, payslips, report cards and reports (print stylesheets are included).
  There is no server-side PDF renderer. CSV and Excel (XLSX) exports are generated on the server.
- **Bank reconciliation** (statement import and auto-matching) is not built. Payroll produces a bank-transfer CSV for upload
  to the bank portal; nothing is transferred automatically.
- **Live transport tracking (GPS)** is not built. Routes, stops, vehicles and student assignments are.
- **Timetable generation** is manual (slot by slot); there is no automatic solver.
- **Offline mode / native mobile apps**: not built. The web app is responsive and works on phones.
- **Multi-language UI**: English only; strings are not yet externalised.
- **AI**: only rule-based early-warning indicators ship. No AI provider is connected and no data leaves the system.

## Data and operations
- Seeded historical data (ledger entries, attendance history) is generated in one pass, so some "created at" timestamps
  cluster at seed time rather than spreading over the year.
- Redis is optional; without it, rate limits are per backend instance (fine for a single instance, not for a cluster).
- The scheduler (automation scans, payment-order expiry, notification dispatch) runs inside the backend. With more than one
  backend instance, enable a single scheduler instance or add a distributed lock (e.g. ShedLock) first.
- Docker images: the multi-stage Dockerfiles were not built end-to-end in the development sandbox (no registry access for
  Maven/npm inside `docker build`). The runtime stages were built from locally compiled artefacts and the full Compose stack
  was started and tested that way. CI builds them from source.
