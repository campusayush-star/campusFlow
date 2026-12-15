package com.campusflow.dashboard;

import com.campusflow.common.security.Auth;
import com.campusflow.common.security.CurrentUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Personal home page data for teacher, staff, student and parent portals. Only the caller's own records are read. */
@Service
public class MyHomeService {
    private final JdbcClient jdbc;

    public MyHomeService(JdbcClient jdbc) { this.jdbc = jdbc; }

    public Map<String, Object> home() {
        CurrentUser u = Auth.user();
        if (u.institutionId() == null) return Map.of("portal", u.portal(), "platform", true);
        LocalDate today = LocalDate.now(ZoneId.of(jdbc.sql("SELECT timezone FROM institution").query(String.class).single()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("today", today);
        out.put("portal", u.portal());
        out.put("unreadNotifications", jdbc.sql("SELECT count(*) FROM notification WHERE recipient_user_id = ? AND channel = 'IN_APP' AND read_at IS NULL")
                .param(u.userId()).query(Long.class).single());
        String audience = switch (u.portal()) { case "STUDENT" -> "STUDENTS"; case "PARENT" -> "PARENTS"; default -> "STAFF"; };
        out.put("notices", jdbc.sql("SELECT id, title, published_at AS \"publishedAt\" FROM notice WHERE published_at IS NOT NULL AND audience IN ('ALL', ?) ORDER BY published_at DESC LIMIT 5")
                .param(audience).query().listOfRows());
        if (u.employeeId() != null) out.put("employee", employee(u.employeeId(), today));
        if (u.studentId() != null) out.put("student", student(u.studentId(), today));
        if (u.guardianId() != null) {
            List<Map<String, Object>> children = new ArrayList<>();
            for (var c : jdbc.sql("""
                    SELECT s.id, s.first_name || ' ' || s.last_name AS name, s.photo_key AS "photoKey", s.is_sample AS sample
                    FROM student_guardian sg JOIN student s ON s.id = sg.student_id WHERE sg.guardian_id = ? ORDER BY s.date_of_birth""")
                    .param(u.guardianId()).query().listOfRows()) {
                var m = new LinkedHashMap<>(c);
                m.putAll(student((UUID) c.get("id"), today));
                children.add(m);
            }
            out.put("children", children);
        }
        return out;
    }

    private Map<String, Object> employee(UUID emp, LocalDate today) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("todayAttendance", jdbc.sql("SELECT status, check_in_at AS \"checkInAt\", check_out_at AS \"checkOutAt\", method FROM staff_attendance WHERE employee_id = ? AND work_date = ?")
                .params(emp, today).query().listOfRows().stream().findFirst().orElse(null));
        m.put("classesToday", jdbc.sql("""
                SELECT t.period_no AS period, t.start_time AS "startTime", t.end_time AS "endTime", t.room, sub.name AS subject,
                       cg.name || ' ' || sec.name AS class, sec.id AS "sectionId", sub.id AS "subjectId",
                       EXISTS (SELECT 1 FROM attendance_session a WHERE a.section_id = sec.id AND a.session_date = :d AND a.period_no IN (0, t.period_no)) AS "attendanceTaken"
                FROM timetable_slot t JOIN section sec ON sec.id = t.section_id JOIN class_group cg ON cg.id = sec.class_group_id JOIN subject sub ON sub.id = t.subject_id
                WHERE t.employee_id = :e AND t.day_of_week = :dow ORDER BY t.period_no""")
                .param("e", emp).param("d", today).param("dow", today.getDayOfWeek().getValue()).query().listOfRows());
        m.put("toEvaluate", jdbc.sql("""
                SELECT count(*) FROM assignment_submission s JOIN assignment a ON a.id = s.assignment_id
                WHERE a.employee_id = ? AND s.status IN ('SUBMITTED','LATE','UNDER_REVIEW')""").param(emp).query(Long.class).single());
        m.put("leaveBalances", jdbc.sql("""
                SELECT lt.code, lt.name, b.allocated, b.used, b.allocated - b.used AS available FROM leave_balance b JOIN leave_type lt ON lt.id = b.leave_type_id
                WHERE b.employee_id = ? AND b.year = ? ORDER BY lt.code""").params(emp, today.getYear()).query().listOfRows());
        m.put("pendingApprovals", jdbc.sql("SELECT count(*) FROM leave_request WHERE approver_employee_id = ? AND status = 'PENDING'").param(emp).query(Long.class).single());
        m.put("lastPayslip", jdbc.sql("""
                SELECT p.id, r.period_year AS year, r.period_month AS month, p.net_pay AS "netPay" FROM payslip p JOIN payroll_run r ON r.id = p.payroll_run_id
                WHERE p.employee_id = ? AND r.status = 'LOCKED' ORDER BY r.period_year DESC, r.period_month DESC LIMIT 1""").param(emp).query().listOfRows().stream().findFirst().orElse(null));
        return m;
    }

    private Map<String, Object> student(UUID sid, LocalDate today) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("class", jdbc.sql("""
                SELECT cg.name || ' ' || sec.name AS class, e.roll_no AS roll FROM enrolment e JOIN section sec ON sec.id = e.section_id
                JOIN class_group cg ON cg.id = sec.class_group_id WHERE e.student_id = ? AND e.status = 'ACTIVE'""").param(sid).query().listOfRows().stream().findFirst().orElse(null));
        m.put("attendance", jdbc.sql("""
                SELECT count(*) AS sessions, count(*) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) AS attended,
                       round(100.0 * count(*) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) / NULLIF(count(*),0), 1) AS percent,
                       (SELECT r2.status FROM attendance_record r2 JOIN attendance_session a2 ON a2.id = r2.session_id WHERE r2.student_id = :s AND a2.session_date = :d ORDER BY a2.period_no LIMIT 1) AS today
                FROM attendance_record r JOIN attendance_session a ON a.id = r.session_id JOIN academic_year y ON y.is_current
                WHERE r.student_id = :s AND a.session_date BETWEEN y.start_date AND :d""").param("s", sid).param("d", today).query().singleRow());
        m.put("fees", jdbc.sql("""
                SELECT COALESCE(sum(amount - concession_amount + fine_amount - fine_waived - paid_amount),0) AS outstanding,
                       COALESCE(sum(amount - concession_amount + fine_amount - fine_waived - paid_amount) FILTER (WHERE due_date < :d),0) AS overdue,
                       min(due_date) FILTER (WHERE due_date >= :d) AS "nextDue"
                FROM student_fee WHERE student_id = :s AND status IN ('DUE','PARTIAL')""").param("s", sid).param("d", today).query().singleRow());
        m.put("assignments", jdbc.sql("""
                SELECT a.id, a.title, sub.name AS subject, a.due_at AS "dueAt", COALESCE(s.status, CASE WHEN a.due_at < now() THEN 'MISSED' ELSE 'NOT_STARTED' END) AS status
                FROM assignment a JOIN enrolment e ON e.section_id = a.section_id AND e.student_id = :s AND e.status = 'ACTIVE' JOIN subject sub ON sub.id = a.subject_id
                LEFT JOIN assignment_submission s ON s.assignment_id = a.id AND s.student_id = :s
                WHERE a.status = 'PUBLISHED' AND a.due_at > now() - interval '7 days' ORDER BY a.due_at LIMIT 6""").param("s", sid).query().listOfRows());
        m.put("latestResult", jdbc.sql("""
                SELECT x.name AS exam, r.percentage, r.grade, r.result_status AS status, r.section_rank AS rank FROM exam_result r JOIN exam x ON x.id = r.exam_id
                WHERE r.student_id = ? AND x.status = 'PUBLISHED' ORDER BY r.published_at DESC LIMIT 1""").param(sid).query().listOfRows().stream().findFirst().orElse(null));
        return m;
    }
}
