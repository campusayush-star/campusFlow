package com.campusflow.audit;

import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Json;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/** Append-only audit trail. Written in the same transaction as the business change. */
@Service
public class AuditService {
    private final JdbcClient jdbc;
    private final Json json;

    public AuditService(JdbcClient jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void record(String action, String entityType, Object entityId, Object before, Object after) {
        var user = Auth.optional();
        UUID inst = user.map(u -> u.institutionId()).orElseGet(() ->
                TenantContext.current().kind() == TenantContext.Kind.TENANT ? TenantContext.current().institutionId() : null);
        jdbc.sql("""
                INSERT INTO audit_log (institution_id, actor_user_id, actor_email, action, entity_type, entity_id, before_state, after_state, ip_address)
                VALUES (?,?,?,?,?,?,?,?,?)""")
                .params(inst, user.map(u -> u.userId()).orElse(null), user.map(u -> u.email()).orElse("system"),
                        action, entityType, entityId == null ? null : entityId.toString(),
                        before == null ? null : json.jsonb(before), after == null ? null : json.jsonb(after), clientIp())
                .update();
    }

    public static String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
            return a.getRequest().getRemoteAddr();
        }
        return null;
    }
}
