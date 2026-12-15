package com.campusflow.institution;

import com.campusflow.audit.AuditService;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class InstitutionController {
    private final JdbcClient jdbc;
    private final PlatformService platform;
    private final AuditService audit;

    public InstitutionController(JdbcClient jdbc, PlatformService platform, AuditService audit) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.audit = audit;
    }

    // ---------------- platform operator ----------------
    @GetMapping("/platform/plans")
    public List<Map<String, Object>> plans() { return platform.plans(); }

    @GetMapping("/platform/institutions")
    public List<Map<String, Object>> institutions() { return platform.institutions(); }

    @PostMapping("/platform/institutions")
    public Map<String, Object> onboard(@RequestBody PlatformService.Onboarding body) { return Map.of("id", platform.onboard(body)); }

    @PostMapping("/platform/institutions/{id}/status")
    public Map<String, Object> status(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        platform.setStatus(id, body.get("status"));
        return Map.of("ok", true);
    }

    @PostMapping("/platform/institutions/{id}/plan")
    public Map<String, Object> plan(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        platform.changePlan(id, body.get("planCode"));
        return Map.of("ok", true);
    }

    // ---------------- institution profile ----------------
    @GetMapping("/institution")
    public Map<String, Object> profile() {
        Auth.user();
        UUID inst = TenantContext.requireInstitutionId();
        Map<String, Object> out = new LinkedHashMap<>(jdbc.sql("""
                SELECT i.id, i.code, i.name, i.legal_name AS "legalName", i.institution_type AS "type", i.address, i.city, i.state,
                       i.phone, i.email, i.website, i.logo_url AS "logoUrl", i.brand_color AS "brandColor", i.timezone, i.currency,
                       i.settings AS settings, p.name AS "planName", p.features AS "features"
                FROM institution i JOIN subscription_plan p ON p.id = i.plan_id WHERE i.id = ?""").param(inst).query().singleRow());
        out.put("campuses", jdbc.sql("SELECT id, code, name, address, latitude, longitude FROM campus ORDER BY name").query().listOfRows());
        out.put("academicYears", jdbc.sql("SELECT id, name, start_date AS \"startDate\", end_date AS \"endDate\", is_current AS \"isCurrent\" FROM academic_year ORDER BY start_date DESC").query().listOfRows());
        out.put("departments", jdbc.sql("SELECT d.id, d.code, d.name, d.campus_id AS \"campusId\", e.first_name || ' ' || e.last_name AS \"head\" FROM department d LEFT JOIN employee e ON e.id = d.head_employee_id ORDER BY d.name").query().listOfRows());
        return out;
    }

    public record ProfileUpdate(@NotBlank String name, String legalName, String address, String city, String state,
                                String phone, String email, String website, String brandColor) {}

    @PutMapping("/institution")
    @Transactional
    public Map<String, Object> update(@Valid @RequestBody ProfileUpdate u) {
        Auth.require("institution.manage");
        UUID inst = TenantContext.requireInstitutionId();
        var before = jdbc.sql("SELECT name, address, phone, email FROM institution WHERE id = ?").param(inst).query().singleRow();
        jdbc.sql("""
                UPDATE institution SET name = ?, legal_name = ?, address = ?, city = ?, state = ?, phone = ?, email = ?, website = ?,
                       brand_color = coalesce(?, brand_color) WHERE id = ?""")
                .params(u.name(), u.legalName(), u.address(), u.city(), u.state(), u.phone(), u.email(), u.website(),
                        u.brandColor() != null && u.brandColor().matches("#[0-9A-Fa-f]{6}") ? u.brandColor() : null, inst).update();
        audit.record("INSTITUTION_UPDATED", "institution", inst, before, u);
        return Map.of("ok", true);
    }

    public record CampusInput(@NotBlank String code, @NotBlank String name, String address, BigDecimal latitude, BigDecimal longitude) {}

    @PostMapping("/institution/campuses")
    @Transactional
    public Map<String, Object> addCampus(@Valid @RequestBody CampusInput c) {
        Auth.require("institution.manage");
        UUID id = jdbc.sql("INSERT INTO campus (institution_id, code, name, address, latitude, longitude) VALUES (?,?,?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), c.code(), c.name(), c.address(), c.latitude(), c.longitude()).query(UUID.class).single();
        audit.record("CAMPUS_CREATED", "campus", id, null, c);
        return Map.of("id", id);
    }

    public record DepartmentInput(@NotBlank String code, @NotBlank String name, UUID campusId) {}

    @PostMapping("/institution/departments")
    @Transactional
    public Map<String, Object> addDepartment(@Valid @RequestBody DepartmentInput d) {
        Auth.require("institution.manage");
        UUID id = jdbc.sql("INSERT INTO department (institution_id, campus_id, code, name) VALUES (?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), d.campusId(), d.code(), d.name()).query(UUID.class).single();
        audit.record("DEPARTMENT_CREATED", "department", id, null, d);
        return Map.of("id", id);
    }

    /** Public branding for the login page (name, colour) by institution code. */
    @GetMapping("/public/institutions/{code}/branding")
    public Map<String, Object> branding(@PathVariable String code) {
        return TenantContext.asSystem(() -> jdbc.sql("SELECT name, brand_color AS \"brandColor\", logo_url AS \"logoUrl\" FROM institution WHERE code = ? AND status = 'ACTIVE'")
                .param(code.toUpperCase()).query().listOfRows().stream().findFirst().orElse(Map.of()));
    }
}
