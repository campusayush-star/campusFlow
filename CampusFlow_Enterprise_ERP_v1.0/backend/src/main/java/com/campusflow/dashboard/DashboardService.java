package com.campusflow.dashboard;

import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.security.CurrentUser;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Json;
import com.campusflow.common.util.SqlArrays;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Command centre: every figure is computed from live tables at request
 * time. Widgets are only returned when the caller holds the permission the
 * widget needs, and campus-scoped users only ever see their campuses.
 */
@Service
public class DashboardService {
    public record Widget(String id, String title, String permission, String size) {}

    public static final List<Widget> WIDGETS = List.of(
            new Widget("kpis", "Key figures", "dashboard.admin", "full"),
            new Widget("attendanceTrend", "Student attendance, last 14 days", "attendance.read", "half"),
            new Widget("feeTrend", "Fee collection", "fees.read", "half"),
            new Widget("outstandingByClass", "Outstanding fees by class", "fees.read", "half"),
            new Widget("staffToday", "Staff attendance today", "staff_attendance.manage", "half"),
            new Widget("admissionsFunnel", "Admissions funnel", "admission.manage", "half"),
            new Widget("expenseByCategory", "Expenses by category", "finance.read", "half"),
            new Widget("approvals", "Pending approvals", "dashboard.admin", "third"),
            new Widget("lowAttendance", "Students below 75% attendance", "attendance.read", "third"),
            new Widget("recentPayments", "Recent verified payments", "fees.read", "third"),
            new Widget("communication", "Messages (7 days)", "automation.manage", "third"),
            new Widget("upcoming", "Upcoming events and exams", "notice.read", "third"));

    private final JdbcClient jdbc;
    private final Json json;

    public DashboardService(JdbcClient jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public List<Widget> available() {
        CurrentUser u = Auth.user();
        return WIDGETS.stream().filter(w -> u.has(w.permission())).toList();
    }

    public List<String> layout() {
        CurrentUser u = Auth.user();
        var stored = jdbc.sql("SELECT widgets::text FROM user_dashboard_layout WHERE user_id = ?").param(u.userId()).query(String.class).optional();
        Set<String> allowed = new HashSet<>(available().stream().map(Widget::id).toList());
        List<String> ids = stored.map(s -> json.read(s, new TypeReference<List<String>>() {}))
                .orElseGet(() -> available().stream().map(Widget::id).toList());
        return ids.stream().filter(allowed::contains).toList();
    }

    @Transactional
    public void saveLayout(List<String> widgetIds) {
        CurrentUser u = Auth.user();
        Set<String> allowed = new HashSet<>(available().stream().map(Widget::id).toList());
        List<String> clean = widgetIds.stream().distinct().filter(allowed::contains).toList();
        jdbc.sql("""
                INSERT INTO user_dashboard_layout (user_id, institution_id, widgets) VALUES (?,?,CAST(? AS jsonb))
                ON CONFLICT (user_id) DO UPDATE SET widgets = EXCLUDED.widgets, updated_at = now()""")
                .params(u.userId(), u.institutionId(), json.write(clean)).update();
    }

    private String campusFilter(UUID requested) {
        CurrentUser u = Auth.user();
        AccessScope scope = u.scope("dashboard.admin");
        boolean restricted = scope != AccessScope.ALL && !u.campusIds().isEmpty();
        if (requested != null) {
            if (restricted && !u.campusIds().contains(requested)) throw ApiException.forbidden("Campus outside your scope");
            return SqlArrays.uuids(List.of(requested));
        }
        return restricted ? SqlArrays.uuids(u.campusIds()) : null;
    }

    public Map<String, Object> data(UUID campusId, LocalDate from, LocalDate to) {
        UUID inst = TenantContext.requireInstitutionId();
        ZoneId zone = ZoneId.of(jdbc.sql("SELECT timezone FROM institution").query(String.class).single());
        LocalDate today = LocalDate.now(zone);
        LocalDate f = from != null ? from : today.withDayOfMonth(1);
        LocalDate t = to != null ? to : today;
        if (t.isBefore(f)) throw ApiException.badRequest("'to' is before 'from'");
        String campuses = campusFilter(campusId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("filters", Map.of("from", f, "to", t, "today", today, "campusId", campusId == null ? "" : campusId));
        Set<String> ids = new HashSet<>(available().stream().map(Widget::id).toList());
        // :c is a uuid[] or NULL; every widget applies the same campus predicate
        if (ids.contains("kpis")) out.put("kpis", kpis(campuses, f, t, today));
        if (ids.contains("attendanceTrend")) out.put("attendanceTrend", q("""
                SELECT a.session_date AS day, round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE')) / NULLIF(count(*),0), 1) AS percent,
                       count(*) FILTER (WHERE r.status = 'ABSENT') AS absent
                FROM attendance_session a JOIN attendance_record r ON r.session_id = a.id JOIN section sec ON sec.id = a.section_id
                WHERE a.session_date BETWEEN CAST(:today AS date) - 13 AND :today AND (CAST(:c AS text) IS NULL OR sec.campus_id = ANY(CAST(:c AS uuid[])))
                GROUP BY a.session_date ORDER BY a.session_date""", campuses, f, t, today));
        if (ids.contains("feeTrend")) out.put("feeTrend", q("""
                SELECT r.issued_at::date AS day, sum(r.amount) AS amount, count(*) AS receipts
                FROM receipt r JOIN student s ON s.id = r.student_id
                WHERE r.issued_at::date BETWEEN :f AND :t AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[])))
                GROUP BY 1 ORDER BY 1""", campuses, f, t, today));
        if (ids.contains("outstandingByClass")) out.put("outstandingByClass", q("""
                SELECT cg.name AS class, sum(sf.amount - sf.concession_amount + sf.fine_amount - sf.fine_waived - sf.paid_amount) AS outstanding,
                       count(DISTINCT sf.student_id) FILTER (WHERE sf.due_date < :today) AS "overdueStudents"
                FROM student_fee sf JOIN student s ON s.id = sf.student_id
                JOIN enrolment e ON e.student_id = s.id AND e.status = 'ACTIVE' JOIN section sec ON sec.id = e.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date <= :t AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[]))) AND CAST(:f AS date) IS NOT NULL
                GROUP BY cg.name, cg.sequence ORDER BY cg.sequence""", campuses, f, t, today));
        if (ids.contains("staffToday")) out.put("staffToday", q("""
                SELECT COALESCE(sa.status, CASE WHEN lr.id IS NOT NULL THEN 'ON_LEAVE' ELSE 'NOT_MARKED' END) AS status, count(*) AS count
                FROM employee e LEFT JOIN staff_attendance sa ON sa.employee_id = e.id AND sa.work_date = :today
                LEFT JOIN leave_request lr ON lr.employee_id = e.id AND lr.status = 'APPROVED' AND CAST(:today AS date) BETWEEN lr.from_date AND lr.to_date
                WHERE e.status = 'ACTIVE' AND (CAST(:c AS text) IS NULL OR e.campus_id = ANY(CAST(:c AS uuid[]))) AND CAST(:f AS date) <= :t
                GROUP BY 1 ORDER BY 2 DESC""", campuses, f, t, today));
        if (ids.contains("admissionsFunnel")) out.put("admissionsFunnel", q("""
                SELECT stage, count(*) AS count FROM admission_enquiry
                WHERE created_at::date BETWEEN CAST(:f AS date) - 180 AND :t AND (CAST(:c AS text) IS NULL OR campus_id = ANY(CAST(:c AS uuid[]))) AND CAST(:today AS date) IS NOT NULL
                GROUP BY stage ORDER BY array_position(ARRAY['NEW','CONTACTED','VISIT_SCHEDULED','APPLICATION','ADMITTED','LOST'], stage)""", campuses, f, t, today));
        if (ids.contains("expenseByCategory")) out.put("expenseByCategory", q("""
                SELECT c.name AS category, sum(v.amount) AS amount FROM expense_voucher v JOIN expense_category c ON c.id = v.expense_category_id
                WHERE v.status IN ('APPROVED','PAID') AND v.expense_date BETWEEN :f AND :t
                GROUP BY c.name ORDER BY 2 DESC""", campuses, f, t, today));
        if (ids.contains("approvals")) out.put("approvals", jdbc.sql("""
                SELECT (SELECT count(*) FROM leave_request WHERE status = 'PENDING') AS leave,
                       (SELECT count(*) FROM expense_voucher WHERE status = 'SUBMITTED') AS expenses,
                       (SELECT count(*) FROM concession WHERE status = 'PENDING') AS concessions,
                       (SELECT count(*) FROM payroll_run WHERE status = 'SUBMITTED') AS payroll,
                       (SELECT count(*) FROM staff_attendance WHERE approval_status = 'PENDING') AS "staffAttendance",
                       (SELECT count(*) FROM exam WHERE status = 'UNDER_APPROVAL') AS marks""").query().singleRow());
        if (ids.contains("lowAttendance")) out.put("lowAttendance", q("""
                SELECT s.id, s.first_name || ' ' || s.last_name AS name, cg.name || ' ' || sec.name AS class,
                       round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) / NULLIF(count(*),0), 1) AS percent
                FROM attendance_record r JOIN attendance_session a ON a.id = r.session_id JOIN student s ON s.id = r.student_id
                JOIN section sec ON sec.id = a.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                WHERE a.session_date BETWEEN CAST(:t AS date) - 60 AND :t AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[])))
                  AND CAST(:f AS date) IS NOT NULL AND CAST(:today AS date) IS NOT NULL
                GROUP BY s.id, s.first_name, s.last_name, cg.name, sec.name
                HAVING count(*) >= 5 AND 100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) / count(*) < 75
                ORDER BY percent LIMIT 10""", campuses, f, t, today));
        if (ids.contains("recentPayments")) out.put("recentPayments", q("""
                SELECT r.receipt_no AS "receiptNo", s.first_name || ' ' || s.last_name AS student, r.amount, r.payment_method AS method, r.issued_at AS "issuedAt"
                FROM receipt r JOIN student s ON s.id = r.student_id
                WHERE (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[]))) AND CAST(:f AS date) IS NOT NULL AND CAST(:t AS date) IS NOT NULL AND CAST(:today AS date) IS NOT NULL
                ORDER BY r.issued_at DESC LIMIT 8""", campuses, f, t, today));
        if (ids.contains("communication")) out.put("communication", jdbc.sql("""
                SELECT channel, count(*) FILTER (WHERE status = 'SENT') AS sent, count(*) FILTER (WHERE status = 'FAILED') AS failed,
                       count(*) FILTER (WHERE status IN ('QUEUED','DEFERRED','SENDING')) AS pending, count(*) FILTER (WHERE status = 'SUPPRESSED') AS suppressed
                FROM notification WHERE created_at > now() - interval '7 days' GROUP BY channel ORDER BY channel""").query().listOfRows());
        if (ids.contains("upcoming")) out.put("upcoming", jdbc.sql("""
                SELECT * FROM (
                  SELECT title, starts_at::date AS date, 'EVENT' AS kind, location FROM calendar_event WHERE starts_at::date BETWEEN :d AND CAST(:d AS date) + 30
                  UNION ALL SELECT name, start_date, 'EXAM', NULL FROM exam WHERE start_date BETWEEN :d AND CAST(:d AS date) + 30
                  UNION ALL SELECT name, holiday_date, 'HOLIDAY', NULL FROM holiday WHERE holiday_date BETWEEN :d AND CAST(:d AS date) + 30
                ) x ORDER BY date LIMIT 10""").param("d", today).query().listOfRows());
        out.put("institutionId", inst);
        return out;
    }

    private List<Map<String, Object>> q(String sql, String campuses, LocalDate f, LocalDate t, LocalDate today) {
        return jdbc.sql(sql).param("c", campuses).param("f", f).param("t", t).param("today", today).query().listOfRows();
    }

    private Map<String, Object> kpis(String c, LocalDate f, LocalDate t, LocalDate today) {
        return jdbc.sql("""
                SELECT
                  (SELECT count(*) FROM student s WHERE s.lifecycle_status = 'ENROLLED' AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[])))) AS students,
                  (SELECT count(*) FROM employee e WHERE e.status = 'ACTIVE' AND (CAST(:c AS text) IS NULL OR e.campus_id = ANY(CAST(:c AS uuid[])))) AS staff,
                  (SELECT round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE')) / NULLIF(count(*),0), 1)
                     FROM attendance_record r JOIN attendance_session a ON a.id = r.session_id JOIN section sec ON sec.id = a.section_id
                     WHERE a.session_date = :today AND (CAST(:c AS text) IS NULL OR sec.campus_id = ANY(CAST(:c AS uuid[])))) AS "attendanceToday",
                  (SELECT count(*) FROM staff_attendance sa JOIN employee e ON e.id = sa.employee_id
                     WHERE sa.work_date = :today AND sa.status IN ('PRESENT','LATE','HALF_DAY') AND (CAST(:c AS text) IS NULL OR e.campus_id = ANY(CAST(:c AS uuid[])))) AS "staffPresent",
                  (SELECT COALESCE(sum(r.amount),0) FROM receipt r JOIN student s ON s.id = r.student_id
                     WHERE r.issued_at::date BETWEEN :f AND :t AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[])))) AS collected,
                  (SELECT COALESCE(sum(sf.amount - sf.concession_amount + sf.fine_amount - sf.fine_waived - sf.paid_amount),0) FROM student_fee sf JOIN student s ON s.id = sf.student_id
                     WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date <= :t AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[])))) AS outstanding,
                  (SELECT count(DISTINCT sf.student_id) FROM student_fee sf JOIN student s ON s.id = sf.student_id
                     WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date < :today AND (CAST(:c AS text) IS NULL OR s.campus_id = ANY(CAST(:c AS uuid[])))) AS "overdueStudents",
                  (SELECT count(*) FROM admission_enquiry ae WHERE ae.stage NOT IN ('ADMITTED','LOST') AND (CAST(:c AS text) IS NULL OR ae.campus_id = ANY(CAST(:c AS uuid[])))) AS "openEnquiries"
                """).param("c", c).param("f", f).param("t", t).param("today", today).query().singleRow();
    }
}
