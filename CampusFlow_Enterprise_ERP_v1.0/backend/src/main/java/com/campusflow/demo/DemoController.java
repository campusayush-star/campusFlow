package com.campusflow.demo;

import com.campusflow.audit.AuditService;
import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Demo-mode helpers. Both endpoints refuse to work unless CF_DEMO_MODE=true,
 * and the application refuses to start in the prod profile with demo mode on
 * (see SecretsGuard), so demo credentials can never be live in production.
 */
@RestController
@RequestMapping("/api/v1")
public class DemoController {
    private final JdbcClient jdbc;
    private final CampusFlowProperties props;
    private final DemoDataSeeder seeder;
    private final AuditService audit;

    public DemoController(JdbcClient jdbc, CampusFlowProperties props, DemoDataSeeder seeder, AuditService audit) {
        this.jdbc = jdbc;
        this.props = props;
        this.seeder = seeder;
        this.audit = audit;
    }

    @GetMapping("/public/demo")
    public Map<String, Object> demo() {
        if (!props.demo().enabled()) return Map.of("enabled", false);
        var accounts = TenantContext.asSystem(() -> jdbc.sql("""
                SELECT u.email, u.full_name AS "name", COALESCE(i.name, 'CampusFlow platform') AS institution, COALESCE(i.code, 'PLATFORM') AS "institutionCode",
                       string_agg(DISTINCT r.name, ', ') AS roles, min(r.portal) AS portal
                FROM app_user u JOIN user_role ur ON ur.user_id = u.id JOIN role r ON r.id = ur.role_id LEFT JOIN institution i ON i.id = u.institution_id
                WHERE u.email LIKE '%.test' AND u.email !~ '^teacher[0-9]'
                GROUP BY u.email, u.full_name, i.name, i.code ORDER BY COALESCE(i.code, ''), u.email""").query().listOfRows());
        return Map.of("enabled", true, "password", DemoSpecs.PASSWORD, "accounts", accounts,
                "notice", "Demonstration environment. All people, institutions and transactions are fictional. Payments use the sandbox gateway.");
    }

    @PostMapping("/demo/reset")
    public Map<String, Object> reset() {
        Auth.require("platform.manage");
        if (!props.demo().enabled()) throw ApiException.forbidden("Demo mode is disabled");
        audit.record("DEMO_RESET_REQUESTED", "platform", null, null, null);
        TenantContext.asSystem(() -> {
            List<String> tables = jdbc.sql("""
                    SELECT tablename FROM pg_tables WHERE schemaname = 'public'
                    AND tablename NOT IN ('flyway_schema_history','permission','subscription_plan')""").query(String.class).list();
            jdbc.sql("TRUNCATE " + String.join(", ", tables.stream().map(t -> "\"" + t + "\"").toList()) + " RESTART IDENTITY CASCADE").update();
        });
        return Map.of("reset", true, "seeded", seeder.seedAll());
    }
}
