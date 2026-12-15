package com.campusflow.automation;

import com.campusflow.audit.AuditService;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Json;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Service
public class AutomationService {
    private static final Set<String> CHANNELS = Set.of("EMAIL", "SMS", "WHATSAPP", "IN_APP", "PUSH");
    private static final Set<String> OPS = Set.of("eq", "neq", "gt", "gte", "lt", "lte", "in", "isEmpty");

    private final JdbcClient jdbc;
    private final Json json;
    private final AuditService audit;

    public AutomationService(JdbcClient jdbc, Json json, AuditService audit) {
        this.jdbc = jdbc;
        this.json = json;
        this.audit = audit;
    }

    public record WorkflowInput(String code, String name, String description, String triggerType, Map<String, Object> triggerConfig,
                                List<Map<String, Object>> conditions, List<Map<String, Object>> actions) {}

    public List<Map<String, Object>> list() {
        Auth.require("automation.manage");
        return jdbc.sql("""
                SELECT w.id, w.code, w.name, w.description, w.trigger_type AS "triggerType", w.trigger_config AS "triggerConfig",
                       w.conditions AS conditions, w.actions AS actions, w.enabled, w.paused_until AS "pausedUntil", w.version,
                       w.updated_at AS "updatedAt",
                       (SELECT count(*) FROM automation_execution e WHERE e.workflow_id = w.id) AS "executions",
                       (SELECT count(*) FROM notification n WHERE n.workflow_id = w.id AND n.status = 'SENT') AS "delivered",
                       (SELECT count(*) FROM notification n WHERE n.workflow_id = w.id AND n.status = 'FAILED') AS "failed",
                       (SELECT count(*) FROM notification n WHERE n.workflow_id = w.id AND n.status = 'SUPPRESSED') AS "suppressed",
                       (SELECT max(created_at) FROM automation_execution e WHERE e.workflow_id = w.id) AS "lastRunAt"
                FROM automation_workflow w ORDER BY w.name""").query().listOfRows();
    }

    @Transactional
    public UUID save(UUID id, WorkflowInput in) {
        Auth.require("automation.manage");
        validate(in);
        UUID inst = TenantContext.requireInstitutionId();
        UUID user = Auth.user().userId();
        if (id == null) {
            id = jdbc.sql("""
                    INSERT INTO automation_workflow (institution_id, code, name, description, trigger_type, trigger_config, conditions, actions, enabled, created_by, updated_by)
                    VALUES (?,?,?,?,?,?::jsonb,?::jsonb,?::jsonb,false,?,?) RETURNING id""")
                    .params(inst, in.code().toUpperCase().replaceAll("[^A-Z0-9_]", "_"), in.name(), in.description(), in.triggerType(),
                            json.write(Optional.ofNullable(in.triggerConfig()).orElse(Map.of())), json.write(Optional.ofNullable(in.conditions()).orElse(List.of())),
                            json.write(in.actions()), user, user).query(UUID.class).single();
        } else {
            snapshot(id, user);
            int n = jdbc.sql("""
                    UPDATE automation_workflow SET name = ?, description = ?, trigger_type = ?, trigger_config = ?::jsonb, conditions = ?::jsonb,
                           actions = ?::jsonb, version = version + 1, updated_by = ?, updated_at = now() WHERE id = ?""")
                    .params(in.name(), in.description(), in.triggerType(), json.write(Optional.ofNullable(in.triggerConfig()).orElse(Map.of())),
                            json.write(Optional.ofNullable(in.conditions()).orElse(List.of())), json.write(in.actions()), user, id).update();
            if (n == 0) throw ApiException.notFound("Workflow");
        }
        audit.record("WORKFLOW_SAVED", "automation_workflow", id, null, in);
        return id;
    }

    @Transactional
    public void setEnabled(UUID id, boolean enabled) {
        Auth.require("automation.manage");
        snapshot(id, Auth.user().userId());
        int n = jdbc.sql("UPDATE automation_workflow SET enabled = ?, paused_until = NULL, version = version + 1, updated_by = ?, updated_at = now() WHERE id = ?")
                .params(enabled, Auth.user().userId(), id).update();
        if (n == 0) throw ApiException.notFound("Workflow");
        audit.record(enabled ? "WORKFLOW_ENABLED" : "WORKFLOW_DISABLED", "automation_workflow", id, null, null);
    }

    @Transactional
    public void pause(UUID id, int hours) {
        Auth.require("automation.manage");
        jdbc.sql("UPDATE automation_workflow SET paused_until = ? WHERE id = ?").params(OffsetDateTime.now().plusHours(hours), id).update();
        audit.record("WORKFLOW_PAUSED", "automation_workflow", id, null, Map.of("hours", hours));
    }

    public List<Map<String, Object>> versions(UUID id) {
        Auth.require("automation.manage");
        return jdbc.sql("""
                SELECT v.version, v.snapshot AS snapshot, u.email AS "changedBy", v.changed_at AS "changedAt"
                FROM automation_workflow_version v LEFT JOIN app_user u ON u.id = v.changed_by WHERE v.workflow_id = ? ORDER BY v.version DESC""")
                .param(id).query().listOfRows();
    }

    public List<Map<String, Object>> executions(UUID workflowId, int limit) {
        Auth.require("automation.manage");
        return jdbc.sql("""
                SELECT e.id, w.name AS "workflow", e.workflow_version AS "version", e.event_key AS "eventKey", e.status, e.detail,
                       e.notifications_created AS "notifications", e.created_at AS "createdAt"
                FROM automation_execution e JOIN automation_workflow w ON w.id = e.workflow_id
                WHERE (CAST(:wf AS uuid) IS NULL OR e.workflow_id = :wf) ORDER BY e.id DESC LIMIT :lim""")
                .param("wf", workflowId).param("lim", Math.min(limit, 500)).query().listOfRows();
    }

    private void snapshot(UUID id, UUID user) {
        jdbc.sql("""
                INSERT INTO automation_workflow_version (institution_id, workflow_id, version, snapshot, changed_by)
                SELECT institution_id, id, version, to_jsonb(w) - 'institution_id', ? FROM automation_workflow w WHERE id = ?
                ON CONFLICT (workflow_id, version) DO NOTHING""").params(user, id).update();
    }

    private void validate(WorkflowInput in) {
        if (in.name() == null || in.name().isBlank()) throw ApiException.badRequest("Workflow name is required");
        var trigger = WorkflowCatalogue.TRIGGERS.stream().filter(t -> t.type().equals(in.triggerType())).findFirst()
                .orElseThrow(() -> ApiException.badRequest("Unknown trigger " + in.triggerType()));
        if (in.actions() == null || in.actions().isEmpty()) throw ApiException.badRequest("Add at least one action");
        for (var a : in.actions()) {
            if (!"NOTIFY".equals(a.get("type"))) throw ApiException.badRequest("Unsupported action type");
            if (!trigger.audiences().contains(String.valueOf(a.get("audience")))) {
                throw ApiException.badRequest("Audience " + a.get("audience") + " is not available for this trigger");
            }
            if (!(a.get("channels") instanceof List<?> ch) || ch.isEmpty() || !ch.stream().allMatch(c -> CHANNELS.contains(String.valueOf(c)))) {
                throw ApiException.badRequest("Choose valid delivery channels");
            }
            Integer tpl = jdbc.sql("SELECT count(*) FROM message_template WHERE code = ?").param(String.valueOf(a.get("template"))).query(Integer.class).single();
            if (tpl == 0) throw ApiException.badRequest("Unknown template " + a.get("template"));
        }
        if (in.conditions() != null) {
            for (var c : in.conditions()) {
                if (!OPS.contains(String.valueOf(c.get("op")))) throw ApiException.badRequest("Unsupported condition operator");
            }
        }
    }
}
