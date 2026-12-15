package com.campusflow.audit;

import com.campusflow.common.security.Auth;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {
    private final JdbcClient jdbc;

    public AuditController(JdbcClient jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String entityType,
                                          @RequestParam(defaultValue = "100") int limit) {
        Auth.require("audit.read");
        return jdbc.sql("""
                SELECT id, actor_email AS "actorEmail", action, entity_type AS "entityType", entity_id AS "entityId",
                       before_state AS "before", after_state AS "after", ip_address AS "ip", created_at AS "createdAt"
                FROM audit_log WHERE (CAST(:et AS text) IS NULL OR entity_type = :et) ORDER BY id DESC LIMIT :lim""")
                .param("et", entityType).param("lim", Math.min(limit, 500)).query().listOfRows();
    }

    @GetMapping("/logins")
    public List<Map<String, Object>> logins(@RequestParam(defaultValue = "100") int limit) {
        Auth.require("audit.read");
        return jdbc.sql("""
                SELECT id, email, success, reason, ip_address AS "ip", user_agent AS "userAgent", created_at AS "createdAt"
                FROM login_history ORDER BY id DESC LIMIT ?""").param(Math.min(limit, 500)).query().listOfRows();
    }

    @GetMapping("/permission-changes")
    public List<Map<String, Object>> permissionChanges() {
        Auth.require("audit.read");
        return jdbc.sql("""
                SELECT l.id, r.name AS "roleName", l.permission_code AS "permission", l.old_scope AS "oldScope",
                       l.new_scope AS "newScope", u.email AS "changedBy", l.changed_at AS "changedAt"
                FROM permission_change_log l JOIN role r ON r.id = l.role_id LEFT JOIN app_user u ON u.id = l.changed_by
                ORDER BY l.id DESC LIMIT 200""").query().listOfRows();
    }
}
