# Integrations setup

Open **Integrations** (admin portal) to see each provider's real state. Statuses mean exactly this:

| Status | Meaning |
|---|---|
| CONNECTED | Live credentials present and the last test succeeded |
| SANDBOX | Test credentials, a local test server (Mailpit) or the built-in simulator |
| MOCK | Simulated adapter: flows, logs and mappings work, nothing leaves CampusFlow |
| NOT_CONFIGURED / DISCONNECTED | Not set up |

Secrets are **never** entered in the UI or stored in the database. Put them in environment variables (or your secret store) and
enter only the variable *name* as the connection's secret reference.

## Razorpay (online fee payments) — implemented, verify with test keys before go-live
1. Create a Razorpay account; in Test Mode generate API keys (`rzp_test_...`).
2. Set `CF_PAYMENT_PROVIDER=razorpay`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`.
3. Dashboard → Webhooks → add `https://<your-domain>/api/v1/payments/webhooks/razorpay` with events
   `payment.captured`, `order.paid`, `payment.failed`; set a webhook secret and put it in `RAZORPAY_WEBHOOK_SECRET`.
4. Restart the backend; Integrations → Razorpay → Test should show SANDBOX (test mode).
5. Acceptance test with test keys: pay a fee as a parent (UPI/card test instruments), confirm: one receipt, ledger entries,
   order PAID; replay the same webhook from the dashboard → no duplicate receipt; let an order expire (5 min) → cannot be paid;
   a failed payment → order FAILED, nothing posted.
6. Go live: switch to live keys and a new live webhook secret via your secret store. Never reuse test secrets.

How it works: the server computes the amount from outstanding fee lines (never trusts the client), creates a Razorpay order,
the browser completes checkout, and settlement happens only after **signature-verified** confirmation (checkout signature or
webhook). Webhook events are stored with their id and de-duplicated; order rows are locked while settling.

**Sandbox gateway** (`CF_PAYMENT_PROVIDER=sandbox`, default): a built-in simulator for demos and tests. It shows a UPI QR for
the demo VPA and "Simulate success/failure" buttons, marks receipts "sandbox, no real money", and signs its webhooks with
`CF_SANDBOX_WEBHOOK_SECRET`. The prod profile should not run with the sandbox for real collections.

## Email (SMTP) — implemented
Set `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `CF_MAIL_FROM`, `CF_MAIL_ENABLED=true`. Any provider works
(Amazon SES, SendGrid SMTP, Zoho Mail, Google Workspace SMTP relay). Configure SPF, DKIM and DMARC for the sender domain.
Locally, Mailpit captures all mail at http://localhost:8025.

## SMS, WhatsApp, push — mock in v1.0
Messages flow through the outbox and are delivered to a mock sender that logs `[sms:mock] to=... body=...`. To go live,
implement `com.campusflow.communication.ChannelSender` for your provider:

```java
/** A delivery adapter for one channel. Implementations must be idempotent per notification id. */
public interface ChannelSender {
    String channel();                              // "SMS", "WHATSAPP", "PUSH", "EMAIL"
    String send(Outgoing message) throws Exception; // returns the provider message id; throw to trigger retry with back-off
    boolean isSandbox();                           // true for mock/sandbox adapters (shown as such in the delivery log)
    record Outgoing(UUID id, String to, String toName, String subject, String body) {}
}
```
- SMS in India: DLT registration (entity, sender id, templates) is mandatory; template ids must match the
  rendered text. Providers: MSG91, Gupshup, Twilio, Kaleyra.
- WhatsApp: WhatsApp Business Platform (Cloud API) with approved message templates and opt-in.
- Push: Firebase Cloud Messaging with device tokens registered from the web app (service worker not included in v1.0).
Channel enablement (Communication → Channels) and per-guardian consents are checked before anything is sent.

## Zoho CRM / People / Books / Analytics — mock in v1.0
The connection records, field mappings, sync log and retry flow exist. Zoho CRM "Sync now" maps admission enquiries to
`MOCK-LEAD-...` ids. A live adapter needs: a Zoho API console client (server-based), the region-specific accounts domain,
OAuth refresh token stored as `ZOHO_REFRESH_TOKEN`, and an implementation in `integration/IntegrationService`.

## Google Workspace / Microsoft Entra ID SSO — not implemented
Planned as OpenID Connect login (Spring Security OAuth2 client) mapping the verified email to an existing CampusFlow user.
Until then, users sign in with email + password (+ optional TOTP MFA).

## AI providers — not connected
See `SECURITY_AND_PRIVACY.md` → AI. Implement `ai.AiService.AiProvider` only with an institution-approved configuration.
