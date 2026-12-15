package com.campusflow.automation;

import com.campusflow.common.events.DomainEvents.TenantEvent;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Json;
import com.campusflow.communication.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;

import java.util.*;

/**
 * Trigger → Conditions → Actions → Delivery → Logs.
 * Runs after the business transaction commits, in its own transaction, so a
 * failing workflow can never roll back the business change. Each
 * (workflow, event) pair executes at most once (unique event key).
 */
@Service
public class AutomationEngine {
    private static final Logger log = LoggerFactory.getLogger(AutomationEngine.class);

    private final JdbcClient jdbc;
    private final EventVariables variables;
    private final RecipientResolver recipients;
    private final NotificationService notifications;
    private final Json json;
    private final TransactionTemplate tx;

    public AutomationEngine(JdbcClient jdbc, EventVariables variables, RecipientResolver recipients, NotificationService notifications,
                            Json json, PlatformTransactionManager tm) {
        this.jdbc = jdbc;
        this.variables = variables;
        this.recipients = recipients;
        this.notifications = notifications;
        this.json = json;
        this.tx = new TransactionTemplate(tm);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEvent(TenantEvent event) {
        try {
            handle(event);
        } catch (RuntimeException e) {
            log.error("Automation failed for event {}: {}", event.eventKey(), e.getMessage(), e);
        }
    }

    public int handle(TenantEvent event) {
        return TenantContext.asTenant(event.institutionId(), () -> tx.execute(s -> process(event)));
    }

    private int process(TenantEvent event) {
        String trigger = variables.triggerType(event);
        var workflows = jdbc.sql("""
                SELECT id, version, conditions::text AS conditions, actions::text AS actions FROM automation_workflow
                WHERE trigger_type = ? AND enabled AND (paused_until IS NULL OR paused_until < now())""")
                .param(trigger).query().listOfRows();
        if (workflows.isEmpty()) return 0;
        Map<String, Object> vars = variables.variables(event);
        int created = 0;
        for (var wf : workflows) {
            UUID wfId = (UUID) wf.get("id");
            Long execId = jdbc.sql("""
                    INSERT INTO automation_execution (institution_id, workflow_id, workflow_version, event_key, status)
                    VALUES (?,?,?,?, 'COMPLETED') ON CONFLICT (workflow_id, event_key) DO NOTHING RETURNING id""")
                    .params(event.institutionId(), wfId, wf.get("version"), event.eventKey()).query(Long.class).optional().orElse(null);
            if (execId == null) continue;    // duplicate event: already handled
            List<Map<String, Object>> conditions = json.read((String) wf.get("conditions"), new TypeReference<>() {});
            if (!ConditionEvaluator.matches(conditions, vars)) {
                jdbc.sql("UPDATE automation_execution SET status = 'SKIPPED', detail = 'Conditions not met' WHERE id = ?").param(execId).update();
                continue;
            }
            int count = 0;
            List<String> failures = new ArrayList<>();
            List<Map<String, Object>> actions = json.read((String) wf.get("actions"), new TypeReference<>() {});
            for (int i = 0; i < actions.size(); i++) {
                var action = actions.get(i);
                if (!"NOTIFY".equals(action.get("type"))) continue;
                @SuppressWarnings("unchecked") List<String> channels = (List<String>) action.getOrDefault("channels", List.of("IN_APP"));
                for (var r : recipients.resolve(String.valueOf(action.get("audience")), vars)) {
                    for (String channel : channels) {
                        try {
                            if (notifications.enqueueFromTemplate(String.valueOf(action.get("template")), channel, r, vars,
                                    event.eventKey() + ":" + wfId + ":" + i + ":" + channel + ":" + (r.userId() != null ? r.userId() : r.email() + r.phone()),
                                    wfId, trigger)) count++;
                        } catch (RuntimeException ex) {
                            failures.add(channel + ": " + ex.getMessage());
                        }
                    }
                }
            }
            String detail = count + " notification(s) queued" + (failures.isEmpty() ? "" : "; errors: " + String.join(", ", failures));
            jdbc.sql("UPDATE automation_execution SET notifications_created = ?, detail = ?, status = ? WHERE id = ?")
                    .params(count, detail.length() > 480 ? detail.substring(0, 480) : detail, failures.isEmpty() ? "COMPLETED" : "FAILED", execId).update();
            created += count;
        }
        return created;
    }
}
