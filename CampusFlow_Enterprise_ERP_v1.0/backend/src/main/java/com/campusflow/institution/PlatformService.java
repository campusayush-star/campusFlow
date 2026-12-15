package com.campusflow.institution;

import com.campusflow.access.AccessControlService;
import com.campusflow.audit.AuditService;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Platform operator functions. The operator manages tenants and plans but
 * cannot read institutional records: tenant data is only touched through
 * aggregate counts and the onboarding routine (system scope).
 */
@Service
public class PlatformService {
    private final JdbcClient jdbc;
    private final AccessControlService access;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final AuditService audit;
    private final InstitutionDefaults defaults;

    public PlatformService(JdbcClient jdbc, AccessControlService access, PasswordEncoder encoder, TransactionTemplate tx,
                           AuditService audit, InstitutionDefaults defaults) {
        this.jdbc = jdbc;
        this.access = access;
        this.encoder = encoder;
        this.tx = tx;
        this.audit = audit;
        this.defaults = defaults;
    }

    public record Onboarding(String code, String name, String institutionType, String planCode, String city, String state,
                             String adminName, String adminEmail, String adminPassword, String campusName,
                             LocalDate yearStart, LocalDate yearEnd) {}

    public List<Map<String, Object>> plans() {
        Auth.require("platform.manage");
        return jdbc.sql("SELECT id, code, name, max_students AS \"maxStudents\", max_employees AS \"maxEmployees\", max_campuses AS \"maxCampuses\", monthly_price AS \"monthlyPrice\", features AS features FROM subscription_plan ORDER BY monthly_price")
                .query().listOfRows();
    }

    public List<Map<String, Object>> institutions() {
        Auth.require("platform.manage");
        var list = jdbc.sql("""
                SELECT i.id, i.code, i.name, i.institution_type AS "type", i.status, i.city, i.state, i.created_at AS "createdAt",
                       p.code AS "planCode", p.name AS "planName", p.max_students AS "maxStudents", p.max_employees AS "maxEmployees"
                FROM institution i JOIN subscription_plan p ON p.id = i.plan_id ORDER BY i.name""").query().listOfRows();
        // Aggregate counts only (no record-level access) for entitlement monitoring.
        Map<UUID, long[]> counts = TenantContext.asSystem(() -> {
            Map<UUID, long[]> m = new java.util.HashMap<>();
            jdbc.sql("SELECT institution_id, count(*) FROM student WHERE lifecycle_status = 'ENROLLED' GROUP BY institution_id")
                    .query((rs, i) -> m.computeIfAbsent((UUID) rs.getObject(1), k -> new long[2])[0] = rs.getLong(2)).list();
            jdbc.sql("SELECT institution_id, count(*) FROM employee WHERE status = 'ACTIVE' GROUP BY institution_id")
                    .query((rs, i) -> m.computeIfAbsent((UUID) rs.getObject(1), k -> new long[2])[1] = rs.getLong(2)).list();
            return m;
        });
        for (var row : list) {
            long[] c = counts.getOrDefault((UUID) row.get("id"), new long[2]);
            row.put("activeStudents", c[0]);
            row.put("activeEmployees", c[1]);
        }
        return list;
    }

    public UUID onboard(Onboarding o) {
        Auth.require("platform.manage");
        return TenantContext.asSystem(() -> tx.execute(s -> {
            UUID planId = jdbc.sql("SELECT id FROM subscription_plan WHERE code = ?").param(o.planCode()).query(UUID.class).optional()
                    .orElseThrow(() -> ApiException.badRequest("Unknown plan"));
            UUID inst = jdbc.sql("""
                    INSERT INTO institution (code, name, legal_name, institution_type, plan_id, status, city, state)
                    VALUES (?,?,?,?,?,'ACTIVE',?,?) RETURNING id""")
                    .params(o.code().toUpperCase(), o.name(), o.name(), o.institutionType(), planId, o.city(), o.state())
                    .query(UUID.class).single();
            UUID campus = jdbc.sql("INSERT INTO campus (institution_id, code, name) VALUES (?, 'MAIN', ?) RETURNING id")
                    .params(inst, o.campusName() == null ? "Main campus" : o.campusName()).query(UUID.class).single();
            LocalDate start = o.yearStart() == null ? LocalDate.of(LocalDate.now().getYear(), 4, 1) : o.yearStart();
            LocalDate end = o.yearEnd() == null ? start.plusYears(1).minusDays(1) : o.yearEnd();
            jdbc.sql("INSERT INTO academic_year (institution_id, name, start_date, end_date, is_current) VALUES (?,?,?,?,true)")
                    .params(inst, start.getYear() + "-" + String.valueOf(end.getYear()).substring(2), start, end).update();
            Map<String, UUID> roles = access.installDefaultRoles(inst);
            defaults.install(inst);
            UUID admin = jdbc.sql("""
                    INSERT INTO app_user (institution_id, email, password_hash, full_name, must_change_password)
                    VALUES (?,?,?,?,true) RETURNING id""")
                    .params(inst, o.adminEmail().toLowerCase(), encoder.encode(o.adminPassword()), o.adminName()).query(UUID.class).single();
            jdbc.sql("INSERT INTO user_role (user_id, role_id, institution_id) VALUES (?,?,?)")
                    .params(admin, roles.get("INSTITUTION_ADMIN"), inst).update();
            audit.record("INSTITUTION_ONBOARDED", "institution", inst, null, Map.of("code", o.code(), "campusId", campus));
            return inst;
        }));
    }

    public void setStatus(UUID institutionId, String status) {
        Auth.require("platform.manage");
        int n = jdbc.sql("UPDATE institution SET status = ? WHERE id = ?").params(status, institutionId).update();
        if (n == 0) throw ApiException.notFound("Institution");
        audit.record("INSTITUTION_STATUS", "institution", institutionId, null, Map.of("status", status));
    }

    public void changePlan(UUID institutionId, String planCode) {
        Auth.require("platform.manage");
        int n = jdbc.sql("UPDATE institution SET plan_id = (SELECT id FROM subscription_plan WHERE code = ?) WHERE id = ?")
                .params(planCode, institutionId).update();
        if (n == 0) throw ApiException.notFound("Institution");
        audit.record("INSTITUTION_PLAN", "institution", institutionId, null, Map.of("plan", planCode));
    }
}
