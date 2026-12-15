package com.campusflow.automation;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.*;

/** Resolves an action audience into concrete recipients with per-channel addresses and consent. */
@Component
public class RecipientResolver {

    public record Recipient(UUID userId, String name, String email, String phone,
                            boolean consentEmail, boolean consentSms, boolean consentWhatsapp, String role) {}

    private final JdbcClient jdbc;

    public RecipientResolver(JdbcClient jdbc) { this.jdbc = jdbc; }

    public List<Recipient> resolve(String audience, Map<String, Object> ctx) {
        UUID studentId = (UUID) ctx.get("_studentId");
        UUID employeeId = (UUID) ctx.get("_employeeId");
        return switch (audience) {
            case "PARENTS" -> studentId == null ? List.of() : guardians(List.of(studentId));
            case "STUDENT" -> studentId == null ? List.of() : students(List.of(studentId));
            case "CLASS_TEACHER" -> studentId == null ? List.of() : employees("""
                    SELECT e.* FROM enrolment en JOIN section s ON s.id = en.section_id JOIN employee e ON e.id = s.class_teacher_employee_id
                    WHERE en.student_id = ? AND en.status = 'ACTIVE'""", studentId);
            case "SUBJECT_TEACHER" -> ctx.get("_assignmentId") == null ? List.of() : employees(
                    "SELECT e.* FROM assignment a JOIN employee e ON e.id = a.employee_id WHERE a.id = ?", ctx.get("_assignmentId"));
            case "FINANCE_STAFF" -> usersWithRole("ACCOUNTANT");
            case "HR_STAFF" -> usersWithRole("HR_MANAGER");
            case "ADMISSION_TEAM" -> { var r = usersWithRole("ADMISSION_COUNSELLOR"); yield r.isEmpty() ? usersWithRole("INSTITUTION_ADMIN") : r; }
            case "PAYROLL_APPROVERS" -> usersWithPermission("payroll.approve");
            case "EMPLOYEE" -> employeeId == null ? List.of() : employees("SELECT e.* FROM employee e WHERE e.id = ?", employeeId);
            case "SUPERVISOR" -> employeeId == null ? List.of() : employees(
                    "SELECT m.* FROM employee e JOIN employee m ON m.id = e.reporting_manager_id WHERE e.id = ?", employeeId);
            case "APPROVER" -> ctx.get("_approverEmployeeId") == null ? usersWithRole("HR_MANAGER")
                    : employees("SELECT e.* FROM employee e WHERE e.id = ?", ctx.get("_approverEmployeeId"));
            case "STUDENTS_OF_EXAM" -> students(examStudents(ctx));
            case "PARENTS_OF_EXAM" -> guardians(examStudents(ctx));
            case "TEACHERS_OF_EXAM" -> ctx.get("_examId") == null ? List.of() : employees("""
                    SELECT DISTINCT e.* FROM exam x JOIN section s ON s.class_group_id = x.class_group_id AND s.academic_year_id = x.academic_year_id
                    JOIN teaching_assignment ta ON ta.section_id = s.id JOIN employee e ON e.id = ta.employee_id WHERE x.id = ?""", ctx.get("_examId"));
            case "ALL_EMPLOYEES_IN_RUN" -> ctx.get("_payrollRunId") == null ? List.of() : employees(
                    "SELECT e.* FROM payslip p JOIN employee e ON e.id = p.employee_id WHERE p.payroll_run_id = ?", ctx.get("_payrollRunId"));
            case "NOTICE_AUDIENCE" -> noticeAudience(String.valueOf(ctx.getOrDefault("_audience", "ALL")));
            default -> List.of();
        };
    }

    @SuppressWarnings("unchecked")
    private List<UUID> examStudents(Map<String, Object> ctx) {
        if (ctx.get("_studentIds") instanceof List<?> l) return (List<UUID>) l;
        if (ctx.get("_examId") == null) return List.of();
        return jdbc.sql("""
                SELECT en.student_id FROM exam x JOIN section s ON s.class_group_id = x.class_group_id AND s.academic_year_id = x.academic_year_id
                JOIN enrolment en ON en.section_id = s.id AND en.status = 'ACTIVE' WHERE x.id = ?""").param(ctx.get("_examId")).query(UUID.class).list();
    }

    private List<Recipient> guardians(List<UUID> studentIds) {
        if (studentIds.isEmpty()) return List.of();
        return jdbc.sql("""
                SELECT DISTINCT g.user_id, g.full_name, g.email, g.phone, g.consent_email, g.consent_sms, g.consent_whatsapp
                FROM student_guardian sg JOIN guardian g ON g.id = sg.guardian_id WHERE sg.student_id = ANY(CAST(? AS uuid[]))""")
                .param(com.campusflow.common.util.SqlArrays.uuids(studentIds))
                .query((rs, i) -> new Recipient((UUID) rs.getObject(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBoolean(5), rs.getBoolean(6), rs.getBoolean(7), "GUARDIAN")).list();
    }

    private List<Recipient> students(List<UUID> studentIds) {
        if (studentIds.isEmpty()) return List.of();
        return jdbc.sql("SELECT user_id, first_name || ' ' || last_name, email, phone FROM student WHERE id = ANY(CAST(? AS uuid[]))")
                .param(com.campusflow.common.util.SqlArrays.uuids(studentIds))
                .query((rs, i) -> new Recipient((UUID) rs.getObject(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        true, false, false, "STUDENT")).list();
    }

    private List<Recipient> employees(String sql, Object param) {
        return jdbc.sql(sql).param(param)
                .query((rs, i) -> new Recipient((UUID) rs.getObject("user_id"), rs.getString("first_name") + " " + rs.getString("last_name"),
                        rs.getString("email"), rs.getString("phone"), true, true, false, "EMPLOYEE")).list();
    }

    private List<Recipient> usersWithRole(String roleCode) {
        return jdbc.sql("""
                SELECT DISTINCT u.id, u.full_name, u.email, u.phone FROM app_user u JOIN user_role ur ON ur.user_id = u.id
                JOIN role r ON r.id = ur.role_id WHERE r.code = ? AND u.status = 'ACTIVE'""").param(roleCode)
                .query((rs, i) -> new Recipient((UUID) rs.getObject(1), rs.getString(2), rs.getString(3), rs.getString(4), true, false, false, roleCode)).list();
    }

    private List<Recipient> usersWithPermission(String perm) {
        return jdbc.sql("""
                SELECT DISTINCT u.id, u.full_name, u.email, u.phone FROM app_user u JOIN user_role ur ON ur.user_id = u.id
                JOIN role_permission rp ON rp.role_id = ur.role_id WHERE rp.permission_code = ? AND u.status = 'ACTIVE'""").param(perm)
                .query((rs, i) -> new Recipient((UUID) rs.getObject(1), rs.getString(2), rs.getString(3), rs.getString(4), true, false, false, "APPROVER")).list();
    }

    private List<Recipient> noticeAudience(String audience) {
        String roles = switch (audience) {
            case "STUDENTS" -> "'STUDENT'";
            case "PARENTS" -> "'PARENT'";
            case "STAFF" -> "'TEACHER','STAFF','DRIVER','ACCOUNTANT','HR_MANAGER','PRINCIPAL','HOD','LIBRARIAN','TRANSPORT_MANAGER','HOSTEL_WARDEN','EXAM_CONTROLLER','ADMISSION_COUNSELLOR'";
            default -> null;
        };
        String sql = "SELECT DISTINCT u.id, u.full_name, u.email, u.phone FROM app_user u JOIN user_role ur ON ur.user_id = u.id JOIN role r ON r.id = ur.role_id WHERE u.status = 'ACTIVE'"
                + (roles == null ? "" : " AND r.code IN (" + roles + ")");
        return jdbc.sql(sql).query((rs, i) -> new Recipient((UUID) rs.getObject(1), rs.getString(2), rs.getString(3), rs.getString(4), true, false, false, "USER")).list();
    }
}
