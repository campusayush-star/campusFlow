package com.campusflow.access;

import com.campusflow.audit.AuditService;
import com.campusflow.common.crypto.Hashing;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Service
public class AccessControlService {
    /** Pairs that should not be held by one role (separation of duties). */
    static final List<String[]> SOD_PAIRS = List.of(
            new String[]{"expense.create", "expense.approve"},
            new String[]{"payroll.prepare", "payroll.approve"},
            new String[]{"fees.collect", "fees.waive"},
            new String[]{"marks.enter", "results.publish"});

    private final JdbcClient jdbc;
    private final AuditService audit;
    private final PasswordEncoder encoder;

    public AccessControlService(JdbcClient jdbc, AuditService audit, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.encoder = encoder;
    }

    /** Creates the default role set for an institution (used by onboarding and demo seeding). */
    @Transactional
    public Map<String, UUID> installDefaultRoles(UUID institutionId) {
        Map<String, UUID> ids = new LinkedHashMap<>();
        for (RoleTemplates.Template t : RoleTemplates.all()) {
            UUID roleId = jdbc.sql("""
                    INSERT INTO role (institution_id, code, name, description, portal, is_system) VALUES (?,?,?,?,?,true) RETURNING id""")
                    .params(institutionId, t.code(), t.name(), t.description(), t.portal()).query(UUID.class).single();
            ids.put(t.code(), roleId);
            t.permissions().forEach((perm, scope) -> jdbc.sql(
                    "INSERT INTO role_permission (role_id, permission_code, institution_id, scope) VALUES (?,?,?,?)")
                    .params(roleId, perm, institutionId, scope.name()).update());
        }
        return ids;
    }

    public List<Map<String, Object>> permissions() {
        return jdbc.sql("SELECT code, module, action, description, sensitive, financial FROM permission WHERE code <> 'platform.manage' ORDER BY module, code")
                .query().listOfRows();
    }

    public Map<String, Object> matrix() {
        Auth.require("access.manage");
        var roles = jdbc.sql("""
                SELECT r.id, r.code, r.name, r.portal, r.is_system AS "isSystem",
                       (SELECT count(*) FROM user_role ur WHERE ur.role_id = r.id) AS "userCount"
                FROM role r WHERE r.institution_id = ? ORDER BY r.is_system DESC, r.name""")
                .param(TenantContext.requireInstitutionId()).query().listOfRows();
        Map<String, Map<String, String>> grants = new LinkedHashMap<>();
        jdbc.sql("SELECT role_id, permission_code, scope FROM role_permission WHERE institution_id = ?")
                .param(TenantContext.requireInstitutionId())
                .query((rs, i) -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)}).list()
                .forEach(g -> grants.computeIfAbsent(g[0], k -> new TreeMap<>()).put(g[1], g[2]));
        List<Map<String, Object>> warnings = new ArrayList<>();
        for (var r : roles) {
            var g = grants.getOrDefault(r.get("id").toString(), Map.of());
            for (String[] pair : SOD_PAIRS) {
                if (g.containsKey(pair[0]) && g.containsKey(pair[1]) && !"INSTITUTION_ADMIN".equals(r.get("code"))) {
                    warnings.add(Map.of("role", r.get("name"), "permissions", List.of(pair[0], pair[1]),
                            "message", "Holding both permissions weakens separation of duties; the system still blocks self-approval."));
                }
            }
        }
        return Map.of("roles", roles, "permissions", permissions(), "grants", grants, "scopes", AccessScope.values(), "sodWarnings", warnings);
    }

    @Transactional
    public void setPermission(UUID roleId, String permission, String scope) {
        var user = Auth.user();
        Auth.require("access.manage");
        var role = jdbc.sql("SELECT code FROM role WHERE id = ? AND institution_id = ?")
                .params(roleId, TenantContext.requireInstitutionId()).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Role"));
        if ("INSTITUTION_ADMIN".equals(role) && ("access.manage".equals(permission) || "users.manage".equals(permission))) {
            throw ApiException.badRequest("The administrator role must keep access management to prevent lock-out");
        }
        if ("platform.manage".equals(permission)) throw ApiException.forbidden("Platform permissions cannot be granted to institution roles");
        String old = jdbc.sql("SELECT scope FROM role_permission WHERE role_id = ? AND permission_code = ?")
                .params(roleId, permission).query(String.class).optional().orElse(null);
        if (scope == null || scope.isBlank() || "NONE".equals(scope)) {
            jdbc.sql("DELETE FROM role_permission WHERE role_id = ? AND permission_code = ?").params(roleId, permission).update();
        } else {
            AccessScope.valueOf(scope);
            jdbc.sql("""
                    INSERT INTO role_permission (role_id, permission_code, institution_id, scope) VALUES (?,?,?,?)
                    ON CONFLICT (role_id, permission_code) DO UPDATE SET scope = EXCLUDED.scope""")
                    .params(roleId, permission, TenantContext.requireInstitutionId(), scope).update();
        }
        jdbc.sql("INSERT INTO permission_change_log (institution_id, role_id, permission_code, old_scope, new_scope, changed_by) VALUES (?,?,?,?,?,?)")
                .params(TenantContext.requireInstitutionId(), roleId, permission, old, scope, user.userId()).update();
        audit.record("PERMISSION_CHANGED", "role", roleId, Map.of("permission", permission, "scope", String.valueOf(old)),
                Map.of("permission", permission, "scope", String.valueOf(scope)));
    }

    @Transactional
    public UUID createRole(String code, String name, String portal, String description, UUID copyFrom) {
        Auth.require("access.manage");
        UUID inst = TenantContext.requireInstitutionId();
        UUID id = jdbc.sql("INSERT INTO role (institution_id, code, name, description, portal) VALUES (?,?,?,?,?) RETURNING id")
                .params(inst, code.toUpperCase().replaceAll("[^A-Z0-9_]", "_"), name, description, portal).query(UUID.class).single();
        if (copyFrom != null) {
            jdbc.sql("""
                    INSERT INTO role_permission (role_id, permission_code, institution_id, scope)
                    SELECT ?, permission_code, institution_id, scope FROM role_permission WHERE role_id = ?""")
                    .params(id, copyFrom).update();
        }
        audit.record("ROLE_CREATED", "role", id, null, Map.of("code", code, "name", name));
        return id;
    }

    public List<Map<String, Object>> users(String q) {
        Auth.require("users.manage");
        return jdbc.sql("""
                SELECT u.id, u.email, u.full_name AS "fullName", u.status, u.mfa_enabled AS "mfaEnabled", u.last_login_at AS "lastLoginAt",
                  coalesce(json_agg(json_build_object('userRoleId', ur.id, 'roleId', r.id, 'role', r.name, 'code', r.code,
                     'campusId', ur.campus_id, 'validUntil', ur.valid_until)) FILTER (WHERE ur.id IS NOT NULL), '[]') AS "roles"
                FROM app_user u LEFT JOIN user_role ur ON ur.user_id = u.id LEFT JOIN role r ON r.id = ur.role_id
                WHERE u.institution_id = :inst AND (CAST(:q AS text) IS NULL OR lower(u.full_name || ' ' || u.email) LIKE '%' || lower(:q) || '%')
                GROUP BY u.id ORDER BY u.full_name LIMIT 300""")
                .param("inst", TenantContext.requireInstitutionId()).param("q", q == null || q.isBlank() ? null : q)
                .query().listOfRows();
    }

    @Transactional
    public Map<String, Object> createUser(String email, String fullName, String phone, UUID roleId, UUID campusId) {
        Auth.require("users.manage");
        UUID inst = TenantContext.requireInstitutionId();
        String temp = "Cf-" + Hashing.randomToken(9) + "9";
        UUID id = jdbc.sql("""
                INSERT INTO app_user (institution_id, email, password_hash, full_name, phone, must_change_password)
                VALUES (?,?,?,?,?,true) RETURNING id""")
                .params(inst, email.trim().toLowerCase(), encoder.encode(temp), fullName, phone).query(UUID.class).single();
        grantRole(id, roleId, campusId, null);
        audit.record("USER_CREATED", "app_user", id, null, Map.of("email", email, "roleId", roleId));
        return Map.of("id", id, "temporaryPassword", temp);
    }

    @Transactional
    public void grantRole(UUID userId, UUID roleId, UUID campusId, OffsetDateTime validUntil) {
        Auth.require("users.manage");
        UUID inst = TenantContext.requireInstitutionId();
        jdbc.sql("SELECT id FROM role WHERE id = ? AND institution_id = ?").params(roleId, inst).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Role"));
        jdbc.sql("""
                INSERT INTO user_role (user_id, role_id, institution_id, campus_id, valid_until, granted_by) VALUES (?,?,?,?,?,?)
                ON CONFLICT (user_id, role_id, campus_id) DO UPDATE SET valid_until = EXCLUDED.valid_until""")
                .params(userId, roleId, inst, campusId, validUntil, Auth.user().userId()).update();
        audit.record("ROLE_GRANTED", "app_user", userId, null, Map.of("roleId", roleId, "validUntil", String.valueOf(validUntil)));
    }

    @Transactional
    public void revokeRole(UUID userId, UUID userRoleId) {
        Auth.require("users.manage");
        int n = jdbc.sql("DELETE FROM user_role WHERE id = ? AND user_id = ?").params(userRoleId, userId).update();
        if (n == 0) throw ApiException.notFound("Role grant");
        audit.record("ROLE_REVOKED", "app_user", userId, Map.of("userRoleId", userRoleId), null);
    }

    @Transactional
    public void setStatus(UUID userId, String status) {
        Auth.require("users.manage");
        if (!Set.of("ACTIVE", "SUSPENDED", "DEACTIVATED").contains(status)) throw ApiException.badRequest("Unsupported status");
        if (userId.equals(Auth.user().userId())) throw ApiException.badRequest("You cannot change your own account status");
        String old = jdbc.sql("SELECT status FROM app_user WHERE id = ?").param(userId).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("User"));
        jdbc.sql("UPDATE app_user SET status = ?, failed_attempts = 0, locked_until = NULL WHERE id = ?").params(status, userId).update();
        if (!"ACTIVE".equals(status)) {
            jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE user_id = ? AND revoked_at IS NULL").param(userId).update();
        }
        audit.record("USER_STATUS_CHANGED", "app_user", userId, Map.of("status", old), Map.of("status", status));
    }

    @Transactional
    public Map<String, Object> resetPassword(UUID userId) {
        Auth.require("users.manage");
        String temp = "Cf-" + Hashing.randomToken(9) + "9";
        int n = jdbc.sql("UPDATE app_user SET password_hash = ?, must_change_password = true, failed_attempts = 0, locked_until = NULL WHERE id = ?")
                .params(encoder.encode(temp), userId).update();
        if (n == 0) throw ApiException.notFound("User");
        jdbc.sql("UPDATE user_session SET revoked_at = now() WHERE user_id = ? AND revoked_at IS NULL").param(userId).update();
        audit.record("PASSWORD_RESET_BY_ADMIN", "app_user", userId, null, null);
        return Map.of("temporaryPassword", temp);
    }
}
