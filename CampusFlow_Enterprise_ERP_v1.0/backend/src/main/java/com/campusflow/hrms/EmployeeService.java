package com.campusflow.hrms;

import com.campusflow.audit.AuditService;
import com.campusflow.common.crypto.FieldEncryptor;
import com.campusflow.common.security.Auth;
import com.campusflow.common.storage.FileService;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Counters;
import com.campusflow.common.web.ApiException;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class EmployeeService {
    private final JdbcClient jdbc;
    private final FieldEncryptor encryptor;
    private final AuditService audit;
    private final Counters counters;
    private final FileService files;
    private final PasswordEncoder encoder;

    public EmployeeService(JdbcClient jdbc, FieldEncryptor encryptor, AuditService audit, Counters counters, FileService files, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encryptor = encryptor;
        this.audit = audit;
        this.counters = counters;
        this.files = files;
        this.encoder = encoder;
    }

    public record EmployeeInput(@NotBlank String firstName, @NotBlank String lastName, @Email String email, String phone, LocalDate dateOfBirth,
                                String gender, @NotBlank String staffCategory, UUID departmentId, UUID designationId, UUID reportingManagerId,
                                @NotNull UUID campusId, @NotNull LocalDate joiningDate, String employmentType, String workLocation,
                                String bankAccount, String bankIfsc, String emergencyContactName, String emergencyContactPhone,
                                UUID shiftId, BigDecimal monthlyBasic, String portalRoleCode) {}

    public List<Map<String, Object>> directory(String q, UUID departmentId, String category) {
        Auth.require("employee.read");
        return jdbc.sql("""
                SELECT e.id, e.employee_code AS "employeeCode", e.first_name || ' ' || e.last_name AS name, e.staff_category AS category,
                       d.name AS department, ds.name AS designation, e.email, e.phone, e.status, c.name AS campus, e.photo_key AS "photoKey",
                       e.is_sample AS "isSample", e.joining_date AS "joiningDate", e.work_location AS "workLocation",
                       m.first_name || ' ' || m.last_name AS manager
                FROM employee e LEFT JOIN department d ON d.id = e.department_id LEFT JOIN designation ds ON ds.id = e.designation_id
                LEFT JOIN campus c ON c.id = e.campus_id LEFT JOIN employee m ON m.id = e.reporting_manager_id
                WHERE e.status <> 'EXITED' AND (CAST(:q AS text) IS NULL OR lower(e.first_name || ' ' || e.last_name || ' ' || e.employee_code) LIKE '%' || lower(:q) || '%')
                  AND (CAST(:dep AS uuid) IS NULL OR e.department_id = :dep) AND (CAST(:cat AS text) IS NULL OR e.staff_category = :cat)
                ORDER BY e.first_name, e.last_name""")
                .param("q", q == null || q.isBlank() ? null : q).param("dep", departmentId).param("cat", category == null || category.isBlank() ? null : category)
                .query().listOfRows().stream().peek(r -> r.put("photoUrl", files.signedUrl((String) r.remove("photoKey")))).toList();
    }

    public Map<String, Object> get(UUID id) {
        var u = Auth.user();
        boolean self = id.equals(u.employeeId());
        if (!self) Auth.require("employee.read");
        var e = new LinkedHashMap<>(jdbc.sql("""
                SELECT e.id, e.employee_code AS "employeeCode", e.first_name AS "firstName", e.last_name AS "lastName", e.email, e.phone,
                       e.date_of_birth AS "dateOfBirth", e.gender, e.staff_category AS "category", e.department_id AS "departmentId", d.name AS department,
                       ds.name AS designation, e.reporting_manager_id AS "reportingManagerId", m.first_name || ' ' || m.last_name AS manager,
                       e.employment_type AS "employmentType", e.joining_date AS "joiningDate", e.status, e.work_location AS "workLocation",
                       e.photo_key AS "photoKey", e.is_sample AS "isSample", e.bank_account_enc AS "bankEnc", e.bank_ifsc AS "bankIfsc", e.pan_masked AS "pan",
                       e.emergency_contact_name AS "emergencyContactName", e.emergency_contact_phone AS "emergencyContactPhone", c.name AS campus
                FROM employee e LEFT JOIN department d ON d.id = e.department_id LEFT JOIN designation ds ON ds.id = e.designation_id
                LEFT JOIN employee m ON m.id = e.reporting_manager_id LEFT JOIN campus c ON c.id = e.campus_id WHERE e.id = ?""")
                .param(id).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Employee")));
        e.put("photoUrl", files.signedUrl((String) e.remove("photoKey")));
        String bank = (String) e.remove("bankEnc");
        if (bank != null) {
            String plain = encryptor.decrypt(bank);
            if (u.has("employee.sensitive.read")) {
                e.put("bankAccount", plain);
                audit.record("SENSITIVE_READ", "employee", id, null, Map.of("field", "bankAccount"));
            } else {
                e.put("bankAccount", FieldEncryptor.mask(plain, 4));
            }
        }
        if (!self && !u.has("employee.manage")) { e.remove("dateOfBirth"); e.remove("emergencyContactPhone"); }
        e.put("shift", jdbc.sql("""
                SELECT s.name, to_char(s.start_time, 'HH24:MI') AS start, to_char(s.end_time, 'HH24:MI') AS "end", s.grace_minutes AS grace, s.weekly_offs AS "weeklyOffs"
                FROM employee_shift es JOIN shift s ON s.id = es.shift_id WHERE es.employee_id = ? AND es.effective_from <= current_date
                AND (es.effective_to IS NULL OR es.effective_to >= current_date) ORDER BY es.effective_from DESC LIMIT 1""")
                .param(id).query().listOfRows().stream().findFirst().orElse(null));
        if (self || u.has("payroll.read") && u.scope("payroll.read") == com.campusflow.common.security.AccessScope.ALL) {
            e.put("salary", jdbc.sql("SELECT monthly_basic AS \"monthlyBasic\", effective_from AS \"effectiveFrom\" FROM salary_structure WHERE employee_id = ? ORDER BY effective_from DESC LIMIT 1")
                    .param(id).query().listOfRows().stream().findFirst().orElse(null));
        }
        return e;
    }

    @Transactional
    public Map<String, Object> create(EmployeeInput in) {
        Auth.require("employee.manage");
        UUID inst = TenantContext.requireInstitutionId();
        String code = "EMP" + String.format("%04d", counters.next(inst, "EMPLOYEE"));
        UUID id = jdbc.sql("""
                INSERT INTO employee (institution_id, campus_id, employee_code, first_name, last_name, email, phone, date_of_birth, gender, staff_category,
                    department_id, designation_id, reporting_manager_id, employment_type, joining_date, work_location, bank_account_enc, bank_ifsc,
                    emergency_contact_name, emergency_contact_phone, status)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?, CASE WHEN ? > current_date THEN 'ONBOARDING' ELSE 'ACTIVE' END) RETURNING id""")
                .params(inst, in.campusId(), code, in.firstName(), in.lastName(), in.email(), in.phone(), in.dateOfBirth(), in.gender(), in.staffCategory(),
                        in.departmentId(), in.designationId(), in.reportingManagerId(), in.employmentType() == null ? "PERMANENT" : in.employmentType(),
                        in.joiningDate(), in.workLocation(), encryptor.encrypt(in.bankAccount()), in.bankIfsc(), in.emergencyContactName(),
                        in.emergencyContactPhone(), in.joiningDate()).query(UUID.class).single();
        if (in.shiftId() != null) assignShift(id, in.shiftId(), in.joiningDate());
        if (in.monthlyBasic() != null) setSalary(id, in.monthlyBasic(), BigDecimal.ZERO, in.joiningDate(), null);
        int year = LocalDate.now().getYear();
        jdbc.sql("""
                INSERT INTO leave_balance (institution_id, employee_id, leave_type_id, year, allocated)
                SELECT ?, ?, id, ?, CASE WHEN code IN ('ML','PL','LWP') THEN annual_quota ELSE round(annual_quota * (13 - ?) / 12.0 * 2) / 2 END FROM leave_type""")
                .params(inst, id, year, Math.max(1, in.joiningDate().getYear() < year ? 1 : in.joiningDate().getMonthValue())).update();
        String tempPassword = null;
        if (in.portalRoleCode() != null && in.email() != null) {
            tempPassword = "Cf-" + com.campusflow.common.crypto.Hashing.randomToken(9) + "9";
            UUID userId = jdbc.sql("INSERT INTO app_user (institution_id, email, password_hash, full_name, phone, must_change_password) VALUES (?,?,?,?,?,true) RETURNING id")
                    .params(inst, in.email().toLowerCase(), encoder.encode(tempPassword), in.firstName() + " " + in.lastName(), in.phone()).query(UUID.class).single();
            UUID role = jdbc.sql("SELECT id FROM role WHERE code = ?").param(in.portalRoleCode()).query(UUID.class).optional()
                    .orElseThrow(() -> ApiException.badRequest("Unknown role " + in.portalRoleCode()));
            jdbc.sql("INSERT INTO user_role (user_id, role_id, institution_id, granted_by) VALUES (?,?,?,?)").params(userId, role, inst, Auth.user().userId()).update();
            jdbc.sql("UPDATE employee SET user_id = ? WHERE id = ?").params(userId, id).update();
        }
        audit.record("EMPLOYEE_CREATED", "employee", id, null, Map.of("code", code, "category", in.staffCategory(), "departmentId", String.valueOf(in.departmentId())));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("employeeCode", code);
        if (tempPassword != null) out.put("temporaryPassword", tempPassword);
        return out;
    }

    @Transactional
    public void assignShift(UUID employeeId, UUID shiftId, LocalDate from) {
        Auth.require("staff_attendance.manage");
        jdbc.sql("UPDATE employee_shift SET effective_to = ? WHERE employee_id = ? AND effective_to IS NULL AND effective_from < ?")
                .params(from.minusDays(1), employeeId, from).update();
        jdbc.sql("INSERT INTO employee_shift (institution_id, employee_id, shift_id, effective_from) VALUES (?,?,?,?)")
                .params(TenantContext.requireInstitutionId(), employeeId, shiftId, from).update();
        audit.record("SHIFT_ASSIGNED", "employee", employeeId, null, Map.of("shiftId", shiftId, "from", from.toString()));
    }

    @Transactional
    public void setSalary(UUID employeeId, BigDecimal basic, BigDecimal otRate, LocalDate from, Map<String, BigDecimal> componentValues) {
        if (!Auth.user().has("payroll.prepare") && !Auth.user().has("employee.manage")) throw ApiException.forbidden("Missing payroll permission");
        UUID inst = TenantContext.requireInstitutionId();
        UUID structure = jdbc.sql("""
                INSERT INTO salary_structure (institution_id, employee_id, effective_from, monthly_basic, overtime_hourly_rate) VALUES (?,?,?,?,?)
                ON CONFLICT (employee_id, effective_from) DO UPDATE SET monthly_basic = EXCLUDED.monthly_basic, overtime_hourly_rate = EXCLUDED.overtime_hourly_rate
                RETURNING id""").params(inst, employeeId, from, basic, otRate).query(UUID.class).single();
        jdbc.sql("DELETE FROM salary_structure_line WHERE salary_structure_id = ?").param(structure).update();
        for (var c : jdbc.sql("SELECT id, code, default_value FROM salary_component WHERE code <> 'BASIC'").query().listOfRows()) {
            BigDecimal v = componentValues != null && componentValues.containsKey((String) c.get("code")) ? componentValues.get(c.get("code")) : (BigDecimal) c.get("default_value");
            if (v == null) continue;
            jdbc.sql("INSERT INTO salary_structure_line (salary_structure_id, salary_component_id, institution_id, value) VALUES (?,?,?,?)")
                    .params(structure, c.get("id"), inst, v).update();
        }
        audit.record("SALARY_STRUCTURE_SET", "employee", employeeId, null, Map.of("basic", basic, "from", from.toString()));
    }

    public Map<String, Object> reference() {
        Auth.require("employee.read");
        return Map.of(
                "departments", jdbc.sql("SELECT id, code, name FROM department ORDER BY name").query().listOfRows(),
                "designations", jdbc.sql("SELECT id, name, staff_category AS category FROM designation ORDER BY name").query().listOfRows(),
                "shifts", jdbc.sql("SELECT id, name, to_char(start_time,'HH24:MI') AS start, to_char(end_time,'HH24:MI') AS \"end\", grace_minutes AS grace, weekly_offs AS \"weeklyOffs\" FROM shift ORDER BY start_time").query().listOfRows(),
                "campuses", jdbc.sql("SELECT id, name FROM campus ORDER BY name").query().listOfRows(),
                "strength", jdbc.sql("""
                        SELECT coalesce(d.name, 'Unassigned') AS department, count(*) AS count FROM employee e LEFT JOIN department d ON d.id = e.department_id
                        WHERE e.status = 'ACTIVE' GROUP BY d.name ORDER BY count DESC""").query().listOfRows(),
                "categories", jdbc.sql("SELECT staff_category AS category, count(*) AS count FROM employee WHERE status = 'ACTIVE' GROUP BY staff_category ORDER BY count DESC").query().listOfRows());
    }

    public Map<String, Object> recruitment() {
        Auth.require("employee.manage");
        return Map.of(
                "openings", jdbc.sql("""
                        SELECT o.id, o.title, o.positions, o.status, d.name AS department,
                               (SELECT count(*) FROM job_applicant a WHERE a.job_opening_id = o.id) AS applicants
                        FROM job_opening o LEFT JOIN department d ON d.id = o.department_id ORDER BY o.created_at DESC""").query().listOfRows(),
                "pipeline", jdbc.sql("""
                        SELECT a.id, a.full_name AS name, a.email, a.stage, o.title AS opening, a.created_at AS "createdAt"
                        FROM job_applicant a JOIN job_opening o ON o.id = a.job_opening_id ORDER BY a.created_at DESC""").query().listOfRows());
    }

    @Transactional
    public void moveApplicant(UUID applicantId, String stage) {
        Auth.require("employee.manage");
        if (!Set.of("APPLIED", "SCREENING", "INTERVIEW", "SELECTED", "OFFERED", "JOINED", "REJECTED").contains(stage)) throw ApiException.badRequest("Unknown stage");
        jdbc.sql("UPDATE job_applicant SET stage = ? WHERE id = ?").params(stage, applicantId).update();
        audit.record("APPLICANT_STAGE", "job_applicant", applicantId, null, Map.of("stage", stage));
    }
}
