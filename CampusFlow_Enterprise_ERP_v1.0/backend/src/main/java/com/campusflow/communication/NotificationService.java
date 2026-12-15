package com.campusflow.communication;

import com.campusflow.automation.RecipientResolver.Recipient;
import com.campusflow.automation.TemplateRenderer;
import com.campusflow.common.tenancy.TenantContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Writes notifications into the transactional outbox. Consent, opt-outs and
 * channel enablement are checked here; a blocked message is stored as
 * SUPPRESSED (with the reason) so the decision is auditable.
 */
@Service
public class NotificationService {
    private final JdbcClient jdbc;

    public NotificationService(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** @return true if a new notification row was created (false for duplicates) */
    public boolean enqueueFromTemplate(String templateCode, String channel, Recipient r, Map<String, Object> vars,
                                       String dedupeKey, UUID workflowId, String category) {
        var tpl = jdbc.sql("""
                SELECT subject, body FROM message_template WHERE code = ? AND channel IN (?, 'ANY') ORDER BY (channel = ?) DESC LIMIT 1""")
                .params(templateCode, channel, channel).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Template " + templateCode + " not found"));
        String subject = TemplateRenderer.render((String) tpl.get("subject"), vars);
        String body = TemplateRenderer.render((String) tpl.get("body"), vars);
        return enqueue(channel, r, subject, body, dedupeKey, workflowId, category);
    }

    public boolean enqueue(String channel, Recipient r, String subject, String body, String dedupeKey, UUID workflowId, String category) {
        UUID inst = TenantContext.requireInstitutionId();
        String address = switch (channel) {
            case "EMAIL" -> r.email();
            case "SMS", "WHATSAPP" -> r.phone();
            default -> null;
        };
        String suppression = suppressionReason(channel, r, address);
        if (dedupeKey.length() > 240) dedupeKey = dedupeKey.substring(0, 240);
        int n = jdbc.sql("""
                INSERT INTO notification (institution_id, channel, recipient_user_id, recipient_name, recipient_address, subject, body,
                                          category, status, last_error, dedupe_key, workflow_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT (institution_id, dedupe_key) DO NOTHING""")
                .params(inst, channel, r.userId(), r.name(), address, subject, body, category,
                        suppression == null ? "QUEUED" : "SUPPRESSED", suppression, dedupeKey, workflowId).update();
        return n > 0;
    }

    private String suppressionReason(String channel, Recipient r, String address) {
        Boolean enabled = jdbc.sql("SELECT enabled FROM channel_config WHERE channel = ?").param(channel).query(Boolean.class).optional().orElse(false);
        if (!enabled) return "Channel " + channel + " is not enabled for this institution";
        if ("IN_APP".equals(channel) || "PUSH".equals(channel)) {
            if (r.userId() == null) return "Recipient has no portal account";
        } else if (address == null || address.isBlank()) {
            return "No " + channel.toLowerCase() + " address on record";
        }
        if ("GUARDIAN".equals(r.role())) {
            if ("EMAIL".equals(channel) && !r.consentEmail()) return "Guardian has not consented to email";
            if ("SMS".equals(channel) && !r.consentSms()) return "Guardian has not consented to SMS";
            if ("WHATSAPP".equals(channel) && !r.consentWhatsapp()) return "Guardian has not opted in to WhatsApp";
        }
        if (r.userId() != null) {
            Boolean optedIn = jdbc.sql("SELECT opted_in FROM communication_preference WHERE user_id = ? AND channel = ?")
                    .params(r.userId(), channel).query(Boolean.class).optional().orElse(true);
            if (!optedIn) return "Recipient opted out of " + channel.toLowerCase();
        }
        return null;
    }
}
