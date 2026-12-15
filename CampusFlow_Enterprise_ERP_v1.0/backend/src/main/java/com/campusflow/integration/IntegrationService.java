package com.campusflow.integration;

import com.campusflow.audit.AuditService;
import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Json;
import com.campusflow.common.web.ApiException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Integrations centre. Credentials are never stored in the database or sent
 * to the browser: a connection only records the NAME of the environment
 * variable / secret-manager entry that holds the secret. Adapters that are
 * not implemented for live use in this release run as clearly labelled mock
 * adapters and never report a fabricated successful live connection.
 */
@Service
public class IntegrationService {
    public record ProviderInfo(String provider, String name, String category, List<String> requiredSecrets, boolean liveAdapter, String notes) {}

    public static final Map<String, ProviderInfo> PROVIDERS = new LinkedHashMap<>();
    static {
        for (var p : List.of(
                new ProviderInfo("RAZORPAY", "Razorpay payments", "PAYMENT", List.of("RAZORPAY_KEY_ID", "RAZORPAY_KEY_SECRET", "RAZORPAY_WEBHOOK_SECRET"), true,
                        "Live adapter: Orders API, checkout signature and webhook HMAC verification. Without keys the built-in sandbox gateway is used."),
                new ProviderInfo("SMTP", "Email (SMTP)", "MESSAGING", List.of("SMTP_HOST", "SMTP_USERNAME", "SMTP_PASSWORD"), true,
                        "Live adapter via Spring Mail. Local development uses Mailpit (no real email leaves the machine)."),
                new ProviderInfo("WHATSAPP_CLOUD", "WhatsApp Business (Cloud API)", "MESSAGING", List.of("WHATSAPP_TOKEN", "WHATSAPP_PHONE_NUMBER_ID"), false,
                        "Mock adapter in v1.0: messages are recorded as sent by the mock provider; no message is delivered. Templates must be pre-approved by Meta before going live."),
                new ProviderInfo("SMS_GATEWAY", "SMS gateway (DLT registered)", "MESSAGING", List.of("SMS_API_KEY", "SMS_SENDER_ID", "SMS_DLT_ENTITY_ID"), false,
                        "Mock adapter in v1.0. Indian SMS requires DLT registration of sender ID and templates."),
                new ProviderInfo("FCM_PUSH", "Mobile push (Firebase Cloud Messaging)", "MESSAGING", List.of("FCM_SERVICE_ACCOUNT_JSON"), false, "Mock adapter in v1.0."),
                new ProviderInfo("ZOHO_CRM", "Zoho CRM (admissions leads)", "CRM", List.of("ZOHO_CLIENT_ID", "ZOHO_CLIENT_SECRET", "ZOHO_REFRESH_TOKEN"), false,
                        "Mock adapter in v1.0: 'Sync now' writes mapping rows with MOCK- ids so the mapping, logs and retry flow can be exercised."),
                new ProviderInfo("ZOHO_PEOPLE", "Zoho People (HR)", "HR", List.of("ZOHO_CLIENT_ID", "ZOHO_CLIENT_SECRET", "ZOHO_REFRESH_TOKEN"), false, "Mock adapter in v1.0."),
                new ProviderInfo("ZOHO_BOOKS", "Zoho Books (accounting)", "ACCOUNTING", List.of("ZOHO_CLIENT_ID", "ZOHO_CLIENT_SECRET", "ZOHO_REFRESH_TOKEN", "ZOHO_BOOKS_ORG_ID"), false, "Mock adapter in v1.0."),
                new ProviderInfo("ZOHO_ANALYTICS", "Zoho Analytics", "ANALYTICS", List.of("ZOHO_CLIENT_ID", "ZOHO_CLIENT_SECRET", "ZOHO_REFRESH_TOKEN"), false, "Mock adapter in v1.0."),
                new ProviderInfo("GOOGLE_WORKSPACE", "Google Workspace SSO", "IDENTITY", List.of("GOOGLE_OIDC_CLIENT_ID", "GOOGLE_OIDC_CLIENT_SECRET"), false,
                        "Not implemented in v1.0: architecture documented (OIDC login mapped to existing users by verified email)."),
                new ProviderInfo("MICROSOFT_ENTRA", "Microsoft Entra ID SSO", "IDENTITY", List.of("ENTRA_TENANT_ID", "ENTRA_CLIENT_ID", "ENTRA_CLIENT_SECRET"), false,
                        "Not implemented in v1.0: architecture documented."))) {
            PROVIDERS.put(p.provider(), p);
        }
    }

    private static final Pattern SECRET_KEY = Pattern.compile("(?i).*(secret|token|password|passwd|apikey|api_key|private).*");
    private static final Pattern ENV_NAME = Pattern.compile("^[A-Z][A-Z0-9_]{2,80}$");

    private final JdbcClient jdbc;
    private final Json json;
    private final AuditService audit;
    private final CampusFlowProperties props;
    private final ObjectProvider<JavaMailSender> mail;

    public IntegrationService(JdbcClient jdbc, Json json, AuditService audit, CampusFlowProperties props, ObjectProvider<JavaMailSender> mail) {
        this.jdbc = jdbc;
        this.json = json;
        this.audit = audit;
        this.props = props;
        this.mail = mail;
    }

    public List<Map<String, Object>> list() {
        Auth.require("integrations.manage");
        var rows = jdbc.sql("""
                SELECT id, provider, category, status, mode, settings::text AS settings, secret_ref AS "secretRef", record_owner AS "recordOwner",
                       sync_direction AS "syncDirection", last_sync_at AS "lastSyncAt", last_error AS "lastError", updated_at AS "updatedAt"
                FROM integration_connection ORDER BY category, provider""").query().listOfRows();
        List<Map<String, Object>> out = new ArrayList<>();
        for (var r : rows) {
            var m = new LinkedHashMap<String, Object>(r);
            m.put("settings", json.tree((String) r.get("settings")));
            ProviderInfo info = PROVIDERS.get((String) r.get("provider"));
            if (info != null) {
                m.put("name", info.name());
                m.put("liveAdapter", info.liveAdapter());
                m.put("notes", info.notes());
                Map<String, Boolean> present = new LinkedHashMap<>();
                for (String s : info.requiredSecrets()) present.put(s, System.getenv(s) != null && !System.getenv(s).isBlank());
                m.put("secretsPresent", present);   // presence only, never values
            }
            out.add(m);
        }
        return out;
    }

    public record ConfigInput(Map<String, Object> settings, String secretRef, String mode, String syncDirection, String recordOwner) {}

    @Transactional
    public void configure(UUID id, ConfigInput in) {
        Auth.require("integrations.manage");
        if (in.settings() != null) for (String k : in.settings().keySet())
            if (SECRET_KEY.matcher(k).matches()) throw ApiException.badRequest("Secrets cannot be stored in settings ('" + k + "'). Put the secret in the environment / secret manager and reference it by name.");
        if (in.secretRef() != null && !in.secretRef().isBlank() && !ENV_NAME.matcher(in.secretRef()).matches())
            throw ApiException.badRequest("Secret reference must be an environment variable name such as ZOHO_REFRESH_TOKEN");
        String provider = jdbc.sql("SELECT provider FROM integration_connection WHERE id = ?").param(id).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Integration"));
        String mode = in.mode() == null ? "MOCK" : in.mode();
        if ("LIVE".equals(mode) && !PROVIDERS.get(provider).liveAdapter())
            throw ApiException.unprocessable("NO_LIVE_ADAPTER", "This release has no live adapter for " + provider + "; it can only run in MOCK mode.");
        jdbc.sql("""
                UPDATE integration_connection SET settings = CAST(? AS jsonb), secret_ref = ?, mode = ?, sync_direction = COALESCE(?, sync_direction),
                       record_owner = COALESCE(?, record_owner), updated_at = now() WHERE id = ?""")
                .params(json.write(in.settings() == null ? Map.of() : in.settings()), in.secretRef(), mode, in.syncDirection(), in.recordOwner(), id).update();
        log(id, "CONFIGURE", "OK", "Settings updated (mode " + mode + ")");
        audit.record("INTEGRATION_CONFIGURED", "integration_connection", id, null, Map.of("provider", provider, "mode", mode));
    }

    @Transactional
    public Map<String, Object> test(UUID id) {
        Auth.require("integrations.manage");
        var c = jdbc.sql("SELECT provider, mode FROM integration_connection WHERE id = ?").param(id).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Integration"));
        String provider = (String) c.get("provider");
        String status;
        String message;
        switch (provider) {
            case "RAZORPAY" -> {
                boolean keys = notBlank(props.payments().razorpayKeyId()) && notBlank(props.payments().razorpayKeySecret()) && notBlank(props.payments().razorpayWebhookSecret());
                if ("razorpay".equalsIgnoreCase(props.payments().provider()) && keys) {
                    status = props.payments().razorpayKeyId().startsWith("rzp_test_") ? "SANDBOX" : "CONNECTED";
                    message = "Razorpay keys present (" + (status.equals("SANDBOX") ? "test mode" : "live mode") + "). Webhook signature verification is active.";
                } else {
                    status = "SANDBOX";
                    message = "Built-in sandbox gateway in use (CF_PAYMENT_PROVIDER=" + props.payments().provider() + "). No real money moves. Set Razorpay keys and CF_PAYMENT_PROVIDER=razorpay to go live.";
                }
            }
            case "SMTP" -> {
                if (!props.mail().enabled()) {
                    status = "NOT_CONFIGURED";
                    message = "Email delivery disabled (CF_MAIL_ENABLED=false): emails are logged, not sent.";
                } else if (mail.getIfAvailable() instanceof JavaMailSenderImpl impl) {
                    try {
                        impl.testConnection();
                        status = impl.getHost() != null && (impl.getHost().contains("mailpit") || impl.getHost().equals("localhost")) ? "SANDBOX" : "CONNECTED";
                        message = "SMTP server " + impl.getHost() + ":" + impl.getPort() + " accepted the connection.";
                    } catch (Exception e) {
                        status = "ERROR";
                        message = "SMTP connection failed: " + e.getMessage();
                    }
                } else {
                    status = "ERROR";
                    message = "No mail sender configured";
                }
            }
            default -> {
                status = "SANDBOX";
                message = "Mock adapter active: no external call was made. " + PROVIDERS.get(provider).notes();
            }
        }
        jdbc.sql("UPDATE integration_connection SET status = ?, last_error = ?, updated_at = now() WHERE id = ?")
                .params(status, "ERROR".equals(status) ? truncate(message) : null, id).update();
        log(id, "TEST", "ERROR".equals(status) ? "FAILED" : "OK", message);
        return Map.of("status", status, "message", message);
    }

    /** Mock CRM sync: maps admission enquiries to MOCK- external ids so mapping, logs and retry can be exercised. */
    @Transactional
    public Map<String, Object> sync(UUID id) {
        Auth.require("integrations.manage");
        var c = jdbc.sql("SELECT provider, mode, status FROM integration_connection WHERE id = ?").param(id).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Integration"));
        if ("DISCONNECTED".equals(c.get("status"))) throw ApiException.conflict("Connection is disconnected");
        if (!"ZOHO_CRM".equals(c.get("provider"))) throw ApiException.unprocessable("SYNC_NOT_AVAILABLE", "Sync is only available for the Zoho CRM mock adapter in this release");
        UUID inst = TenantContext.requireInstitutionId();
        int n = jdbc.sql("""
                INSERT INTO integration_mapping (institution_id, provider, entity_type, local_id, external_id)
                SELECT institution_id, 'ZOHO_CRM', 'ADMISSION_ENQUIRY', id, 'MOCK-LEAD-' || substr(md5(id::text), 1, 10) FROM admission_enquiry
                ON CONFLICT DO NOTHING""").update();
        jdbc.sql("UPDATE admission_enquiry ae SET external_ref = m.external_id FROM integration_mapping m WHERE m.local_id = ae.id AND m.provider = 'ZOHO_CRM' AND ae.external_ref IS NULL").update();
        jdbc.sql("UPDATE integration_connection SET last_sync_at = now(), status = 'SANDBOX', updated_at = now() WHERE id = ?").param(id).update();
        String msg = "Mock sync mapped " + n + " new enquiries (no data left CampusFlow)";
        log(id, "SYNC", "OK", msg);
        return Map.of("mapped", n, "message", msg, "institutionId", inst);
    }

    @Transactional
    public void disconnect(UUID id) {
        Auth.require("integrations.manage");
        int n = jdbc.sql("UPDATE integration_connection SET status = 'DISCONNECTED', mode = 'MOCK', secret_ref = NULL, updated_at = now() WHERE id = ?").param(id).update();
        if (n == 0) throw ApiException.notFound("Integration");
        log(id, "DISCONNECT", "OK", "Disconnected; secret reference removed");
        audit.record("INTEGRATION_DISCONNECTED", "integration_connection", id, null, null);
    }

    public List<Map<String, Object>> logs(UUID id) {
        Auth.require("integrations.manage");
        return jdbc.sql("SELECT id, operation, status, message, created_at AS \"createdAt\" FROM integration_log WHERE connection_id = ? ORDER BY id DESC LIMIT 100")
                .param(id).query().listOfRows();
    }

    public List<Map<String, Object>> mappings(String provider) {
        Auth.require("integrations.manage");
        return jdbc.sql("SELECT entity_type AS \"entityType\", local_id AS \"localId\", external_id AS \"externalId\" FROM integration_mapping WHERE provider = ? ORDER BY entity_type LIMIT 500")
                .param(provider).query().listOfRows();
    }

    private void log(UUID connectionId, String op, String status, String message) {
        jdbc.sql("INSERT INTO integration_log (institution_id, connection_id, operation, status, message) VALUES (?,?,?,?,?)")
                .params(TenantContext.requireInstitutionId(), connectionId, op, status, truncate(message)).update();
    }

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }

    private static String truncate(String s) { return s == null ? null : s.length() > 490 ? s.substring(0, 490) : s; }
}
