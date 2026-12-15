package com.campusflow.communication;

import com.campusflow.audit.AuditService;
import com.campusflow.automation.RecipientResolver;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/communication")
public class CommunicationController {
    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final NotificationDispatcher dispatcher;
    private final RecipientResolver resolver;

    public CommunicationController(JdbcClient jdbc, ApplicationEventPublisher events, AuditService audit, NotificationDispatcher dispatcher,
                                   RecipientResolver resolver) {
        this.resolver = resolver;
        this.jdbc = jdbc;
        this.events = events;
        this.audit = audit;
        this.dispatcher = dispatcher;
    }

    /** The signed-in user's in-app inbox. */
    @GetMapping("/inbox")
    public List<Map<String, Object>> inbox() {
        return jdbc.sql("""
                SELECT id, subject, body, category, created_at AS "createdAt", read_at AS "readAt" FROM notification
                WHERE recipient_user_id = ? AND channel = 'IN_APP' AND status = 'SENT' ORDER BY created_at DESC LIMIT 50""")
                .param(Auth.user().userId()).query().listOfRows();
    }

    @PostMapping("/inbox/{id}/read")
    public Map<String, Object> read(@PathVariable UUID id) {
        jdbc.sql("UPDATE notification SET read_at = now() WHERE id = ? AND recipient_user_id = ?").params(id, Auth.user().userId()).update();
        return Map.of("ok", true);
    }

    @GetMapping("/deliveries")
    public List<Map<String, Object>> deliveries(@RequestParam(required = false) String status, @RequestParam(required = false) String channel) {
        Auth.require("automation.manage");
        return jdbc.sql("""
                SELECT n.id, n.channel, n.recipient_name AS "recipient", n.recipient_address AS "address", n.subject, n.category, n.status,
                       n.attempts, n.last_error AS "lastError", n.provider_message_id AS "providerMessageId", n.created_at AS "createdAt",
                       n.sent_at AS "sentAt", w.name AS "workflow"
                FROM notification n LEFT JOIN automation_workflow w ON w.id = n.workflow_id
                WHERE (CAST(:st AS text) IS NULL OR n.status = :st) AND (CAST(:ch AS text) IS NULL OR n.channel = :ch)
                ORDER BY n.created_at DESC LIMIT 300""").param("st", status).param("ch", channel).query().listOfRows();
    }

    @GetMapping("/deliveries/summary")
    public List<Map<String, Object>> summary() {
        Auth.require("automation.manage");
        return jdbc.sql("SELECT channel, status, count(*) AS count FROM notification GROUP BY channel, status ORDER BY channel, status").query().listOfRows();
    }

    /** Manual override: retry a failed or suppressed delivery. */
    @PostMapping("/deliveries/{id}/retry")
    public Map<String, Object> retry(@PathVariable UUID id) {
        Auth.require("automation.manage");
        jdbc.sql("UPDATE notification SET status = 'QUEUED', next_attempt_at = now(), attempts = 0 WHERE id = ? AND status = 'FAILED'").param(id).update();
        return Map.of("ok", true);
    }

    @PostMapping("/dispatch-now")
    public Map<String, Object> dispatchNow() {
        Auth.require("automation.manage");
        return Map.of("processed", dispatcher.dispatchBatch(200));
    }

    @GetMapping("/channels")
    public List<Map<String, Object>> channels() {
        Auth.require("automation.manage");
        return jdbc.sql("""
                SELECT id, channel, provider, enabled, sandbox, sender_id AS "senderId", secret_ref AS "secretRef",
                       to_char(quiet_hours_start, 'HH24:MI') AS "quietStart", to_char(quiet_hours_end, 'HH24:MI') AS "quietEnd"
                FROM channel_config ORDER BY channel""").query().listOfRows();
    }

    @PutMapping("/channels/{id}")
    @Transactional
    public Map<String, Object> updateChannel(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Auth.require("automation.manage");
        jdbc.sql("""
                UPDATE channel_config SET enabled = ?, sender_id = ?, quiet_hours_start = CAST(? AS time), quiet_hours_end = CAST(? AS time) WHERE id = ?""")
                .params(Boolean.TRUE.equals(body.get("enabled")), body.get("senderId"), body.get("quietStart"), body.get("quietEnd"), id).update();
        audit.record("CHANNEL_UPDATED", "channel_config", id, null, body);
        return Map.of("ok", true);
    }

    @PutMapping("/preferences/{channel}")
    public Map<String, Object> preference(@PathVariable String channel, @RequestBody Map<String, Boolean> body) {
        var u = Auth.user();
        jdbc.sql("""
                INSERT INTO communication_preference (institution_id, user_id, channel, opted_in) VALUES (?,?,?,?)
                ON CONFLICT (user_id, channel) DO UPDATE SET opted_in = EXCLUDED.opted_in, updated_at = now()""")
                .params(u.institutionId(), u.userId(), channel, Boolean.TRUE.equals(body.get("optedIn"))).update();
        return Map.of("ok", true);
    }

    // ------------------------------- notices -------------------------------
    @GetMapping("/notices")
    public List<Map<String, Object>> notices() {
        Auth.require("notice.read");
        String portal = Auth.user().portal();
        String audience = switch (portal) { case "STUDENT" -> "STUDENTS"; case "PARENT" -> "PARENTS"; default -> "STAFF"; };
        boolean admin = Auth.user().has("communication.send");
        return jdbc.sql("""
                SELECT n.id, n.title, n.body, n.audience, n.published_at AS "publishedAt", u.full_name AS "author" FROM notice n
                LEFT JOIN app_user u ON u.id = n.created_by WHERE (? OR n.audience IN ('ALL', ?)) ORDER BY n.published_at DESC LIMIT 50""")
                .params(admin, audience).query().listOfRows();
    }

    public record NoticeInput(@NotBlank String title, @NotBlank String body, @NotBlank String audience) {}

    @PostMapping("/notices")
    @Transactional
    public Map<String, Object> publish(@Valid @RequestBody NoticeInput in) {
        Auth.require("communication.send");
        UUID id = jdbc.sql("INSERT INTO notice (institution_id, title, body, audience, created_by) VALUES (?,?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), in.title(), in.body(), in.audience(), Auth.user().userId()).query(UUID.class).single();
        audit.record("NOTICE_PUBLISHED", "notice", id, null, in);
        events.publishEvent(new DomainEvents.NoticePublished(TenantContext.requireInstitutionId(), id, in.title(), in.audience()));
        return Map.of("id", id);
    }

    @GetMapping("/events")
    public List<Map<String, Object>> calendar() {
        return jdbc.sql("SELECT id, title, location, starts_at AS \"startsAt\", audience FROM calendar_event WHERE starts_at > now() - interval '1 day' ORDER BY starts_at LIMIT 20")
                .query().listOfRows();
    }

    /** Kept for API completeness: resolves who a workflow audience would reach (preview in Automation Studio). */
    @GetMapping("/audience-preview")
    public Map<String, Object> preview(@RequestParam String audience, @RequestParam(required = false) UUID studentId) {
        Auth.require("automation.manage");
        Map<String, Object> ctx = new java.util.HashMap<>();
        if (studentId != null) ctx.put("_studentId", studentId);
        var list = resolver.resolve(audience, ctx);
        return Map.of("count", list.size(), "sample", list.stream().limit(5).map(r -> r.name()).toList());
    }
}
