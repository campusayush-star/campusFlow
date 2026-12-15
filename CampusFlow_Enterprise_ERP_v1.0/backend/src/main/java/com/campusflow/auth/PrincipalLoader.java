package com.campusflow.auth;

import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.CurrentUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.*;

/** Assembles the effective permissions of a user from active (non-expired) role grants. Runs in system scope. */
@Component
public class PrincipalLoader {
    private final JdbcClient jdbc;

    public PrincipalLoader(JdbcClient jdbc) { this.jdbc = jdbc; }

    public CurrentUser load(UUID userId) {
        var user = jdbc.sql("SELECT id, institution_id, email, full_name FROM app_user WHERE id = ?")
                .param(userId).query().singleRow();
        UUID inst = (UUID) user.get("institution_id");

        List<Map<String, Object>> grants = jdbc.sql("""
                SELECT r.code, r.portal, ur.campus_id
                FROM user_role ur JOIN role r ON r.id = ur.role_id
                WHERE ur.user_id = ? AND ur.valid_from <= now() AND (ur.valid_until IS NULL OR ur.valid_until > now())""")
                .param(userId).query().listOfRows();
        List<String> roles = grants.stream().map(g -> (String) g.get("code")).distinct().toList();
        Set<UUID> campuses = new HashSet<>();
        boolean unrestricted = false;
        for (var g : grants) {
            if (g.get("campus_id") == null) unrestricted = true; else campuses.add((UUID) g.get("campus_id"));
        }
        if (unrestricted) campuses.clear();

        Map<String, AccessScope> perms = new TreeMap<>();
        jdbc.sql("""
                SELECT rp.permission_code, rp.scope
                FROM user_role ur JOIN role_permission rp ON rp.role_id = ur.role_id
                WHERE ur.user_id = ? AND ur.valid_from <= now() AND (ur.valid_until IS NULL OR ur.valid_until > now())""")
                .param(userId).query((rs, i) -> Map.entry(rs.getString(1), AccessScope.valueOf(rs.getString(2))))
                .list().forEach(e -> perms.merge(e.getKey(), e.getValue(), AccessScope::broadest));

        UUID employeeId = optionalId("SELECT id FROM employee WHERE user_id = ?", userId);
        UUID studentId = optionalId("SELECT id FROM student WHERE user_id = ?", userId);
        UUID guardianId = optionalId("SELECT id FROM guardian WHERE user_id = ?", userId);
        String portal = grants.isEmpty() ? "NONE" : portalOf(grants);

        return new CurrentUser(userId, inst, (String) user.get("email"), (String) user.get("full_name"), roles,
                perms, campuses, employeeId, studentId, guardianId, portal);
    }

    private static String portalOf(List<Map<String, Object>> grants) {
        List<String> order = List.of("PLATFORM", "ADMIN", "FINANCE", "HR", "TEACHER", "STAFF", "STUDENT", "PARENT");
        return grants.stream().map(g -> (String) g.get("portal"))
                .min(Comparator.comparingInt(p -> order.indexOf(p) < 0 ? 99 : order.indexOf(p))).orElse("STAFF");
    }

    private UUID optionalId(String sql, UUID userId) {
        return jdbc.sql(sql).param(userId).query(UUID.class).optional().orElse(null);
    }
}
