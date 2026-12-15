package com.campusflow.attendance;

import com.campusflow.audit.AuditService;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.storage.FileService;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import com.campusflow.student.StudentAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class AttendanceService {
    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final FileService files;

    public AttendanceService(JdbcClient jdbc, StudentAccess access, ApplicationEventPublisher events, AuditService audit, FileService files) {
        this.jdbc = jdbc;
        this.access = access;
        this.events = events;
        this.audit = audit;
        this.files = files;
    }

    public record Mark(@NotNull UUID studentId, @NotNull @Pattern(regexp = "PRESENT|ABSENT|LATE|EXCUSED") String status, String remark) {}
    public record SubmitInput(@NotNull UUID sectionId, UUID subjectId, UUID timetableSlotId, @NotNull LocalDate date, int periodNo,
                              @NotEmpty List<@Valid Mark> records) {}

    public Map<String, Object> roster(UUID sectionId, LocalDate date, int periodNo) {
        access.assertSectionAccess("attendance.mark", sectionId);
        var session = jdbc.sql("SELECT id, status, submitted_at FROM attendance_session WHERE section_id = ? AND session_date = ? AND period_no = ?")
                .params(sectionId, date, periodNo).query().listOfRows().stream().findFirst().orElse(null);
        UUID sessionId = session == null ? null : (UUID) session.get("id");
        var students = jdbc.sql("""
                SELECT s.id AS "studentId", s.first_name || ' ' || s.last_name AS "name", s.admission_no AS "admissionNo", en.roll_no AS "rollNo",
                       s.photo_key AS "photoKey", s.is_sample AS "isSample", ar.id AS "recordId", ar.status, ar.remark
                FROM enrolment en JOIN student s ON s.id = en.student_id
                LEFT JOIN attendance_record ar ON ar.student_id = s.id AND ar.session_id = CAST(:sid AS uuid)
                WHERE en.section_id = :sec AND en.status = 'ACTIVE' ORDER BY en.roll_no, s.first_name""")
                .param("sid", sessionId).param("sec", sectionId).query().listOfRows();
        students.forEach(r -> r.put("photoUrl", files.signedUrl((String) r.remove("photoKey"))));
        var sec = jdbc.sql("SELECT cg.name || ' ' || s.name AS label, s.room FROM section s JOIN class_group cg ON cg.id = s.class_group_id WHERE s.id = ?")
                .param(sectionId).query().singleRow();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("section", sec.get("label"));
        out.put("room", sec.get("room"));
        out.put("date", date);
        out.put("periodNo", periodNo);
        out.put("sessionId", sessionId);
        out.put("submittedAt", session == null ? null : session.get("submitted_at"));
        out.put("students", students);
        out.put("strength", strength(students));
        return out;
    }

    static Map<String, Object> strength(List<Map<String, Object>> students) {
        long total = students.size();
        long present = students.stream().filter(s -> "PRESENT".equals(s.get("status"))).count();
        long late = students.stream().filter(s -> "LATE".equals(s.get("status"))).count();
        long absent = students.stream().filter(s -> "ABSENT".equals(s.get("status"))).count();
        long excused = students.stream().filter(s -> "EXCUSED".equals(s.get("status"))).count();
        return Map.of("total", total, "present", present, "late", late, "absent", absent, "excused", excused,
                "unmarked", total - present - late - absent - excused, "percentage", percentage(present + late, total - excused));
    }

    public static double percentage(long attended, long denominator) {
        return denominator <= 0 ? 0 : Math.round(attended * 1000.0 / denominator) / 10.0;
    }

    @Transactional
    public Map<String, Object> submit(SubmitInput in) {
        access.assertSectionAccess("attendance.mark", in.sectionId());
        UUID inst = TenantContext.requireInstitutionId();
        LocalDate today = LocalDate.now(zone());
        if (in.date().isAfter(today)) throw ApiException.badRequest("Attendance cannot be marked for a future date");
        if (Auth.require("attendance.mark") == AccessScope.ASSIGNED && in.date().isBefore(today.minusDays(1))) {
            throw ApiException.badRequest("Teachers can mark attendance for today or yesterday; older registers need an authorised correction");
        }
        Set<UUID> roster = new HashSet<>(jdbc.sql("SELECT student_id FROM enrolment WHERE section_id = ? AND status = 'ACTIVE'")
                .param(in.sectionId()).query(UUID.class).list());
        for (Mark m : in.records()) {
            if (!roster.contains(m.studentId())) throw ApiException.badRequest("A student in the submission is not enrolled in this class");
        }
        boolean exists = jdbc.sql("SELECT count(*) FROM attendance_session WHERE section_id = ? AND session_date = ? AND period_no = ?")
                .params(in.sectionId(), in.date(), in.periodNo()).query(Long.class).single() > 0;
        if (exists) throw ApiException.conflict("Attendance for this session was already submitted. Use correction to change a record.");
        UUID sessionId = jdbc.sql("""
                INSERT INTO attendance_session (institution_id, section_id, subject_id, timetable_slot_id, session_date, period_no, taken_by_employee_id, status, submitted_at)
                VALUES (?,?,?,?,?,?,?, 'SUBMITTED', now()) RETURNING id""")
                .params(inst, in.sectionId(), in.subjectId(), in.timetableSlotId(), in.date(), in.periodNo(), Auth.user().employeeId())
                .query(UUID.class).single();
        String subjectName = in.subjectId() == null ? null : jdbc.sql("SELECT name FROM subject WHERE id = ?").param(in.subjectId()).query(String.class).single();
        int absent = 0;
        for (Mark m : in.records()) {
            jdbc.sql("INSERT INTO attendance_record (institution_id, session_id, student_id, status, remark) VALUES (?,?,?,?,?)")
                    .params(inst, sessionId, m.studentId(), m.status(), m.remark()).update();
            if ("ABSENT".equals(m.status())) {
                absent++;
                events.publishEvent(new DomainEvents.StudentMarkedAbsent(inst, sessionId, m.studentId(), in.sectionId(), in.date(), in.periodNo(), subjectName));
            }
        }
        audit.record("ATTENDANCE_SUBMITTED", "attendance_session", sessionId, null,
                Map.of("sectionId", in.sectionId(), "date", in.date().toString(), "period", in.periodNo(), "records", in.records().size(), "absent", absent));
        return Map.of("sessionId", sessionId, "recorded", in.records().size(), "absent", absent,
                "unmarked", roster.size() - in.records().size());
    }

    @Transactional
    public void correct(UUID recordId, String status, String reason) {
        AccessScope scope = Auth.require("attendance.correct");
        if (reason == null || reason.isBlank()) throw ApiException.badRequest("A reason is required for corrections");
        if (!Set.of("PRESENT", "ABSENT", "LATE", "EXCUSED").contains(status)) throw ApiException.badRequest("Invalid status");
        var rec = jdbc.sql("""
                SELECT ar.id, ar.status, ar.student_id, s.section_id, s.session_date, s.period_no, s.id AS session_id, s.subject_id, s.submitted_at
                FROM attendance_record ar JOIN attendance_session s ON s.id = ar.session_id WHERE ar.id = ?""")
                .param(recordId).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Attendance record"));
        access.assertSectionAccess("attendance.correct", (UUID) rec.get("section_id"));
        if (scope == AccessScope.ASSIGNED) {
            int windowHours = jdbc.sql("SELECT coalesce((settings->'attendance'->>'correctionWindowHours')::int, 48) FROM institution")
                    .query(Integer.class).single();
            OffsetDateTime submitted = com.campusflow.common.util.Times.odt(rec.get("submitted_at"));
            if (submitted != null && submitted.plusHours(windowHours).isBefore(OffsetDateTime.now())) {
                throw ApiException.forbidden("The correction window of " + windowHours + " hours has passed; ask an administrator");
            }
        }
        String old = (String) rec.get("status");
        if (old.equals(status)) return;
        jdbc.sql("UPDATE attendance_record SET status = ? WHERE id = ?").params(status, recordId).update();
        jdbc.sql("INSERT INTO attendance_correction (institution_id, record_id, old_status, new_status, reason, corrected_by) VALUES (?,?,?,?,?,?)")
                .params(TenantContext.requireInstitutionId(), recordId, old, status, reason, Auth.user().userId()).update();
        audit.record("ATTENDANCE_CORRECTED", "attendance_record", recordId, Map.of("status", old), Map.of("status", status, "reason", reason));
        if ("ABSENT".equals(status)) {
            events.publishEvent(new DomainEvents.StudentMarkedAbsent(TenantContext.requireInstitutionId(), (UUID) rec.get("session_id"),
                    (UUID) rec.get("student_id"), (UUID) rec.get("section_id"), ((java.sql.Date) rec.get("session_date")).toLocalDate(),
                    ((Number) rec.get("period_no")).intValue(), null));
        }
    }

    public Map<String, Object> studentSummary(UUID studentId, YearMonth month) {
        access.assertAccess("attendance.read", studentId);
        LocalDate from = month.atDay(1), to = month.atEndOfMonth();
        var rows = jdbc.sql("""
                SELECT s.session_date AS "date", s.period_no AS "period", coalesce(sub.name, 'Daily register') AS "subject", ar.status, ar.remark
                FROM attendance_record ar JOIN attendance_session s ON s.id = ar.session_id LEFT JOIN subject sub ON sub.id = s.subject_id
                WHERE ar.student_id = ? AND s.session_date BETWEEN ? AND ? ORDER BY s.session_date DESC, s.period_no""")
                .params(studentId, from, to).query().listOfRows();
        var overall = jdbc.sql("""
                SELECT count(*) FILTER (WHERE ar.status IN ('PRESENT','LATE')) AS attended, count(*) FILTER (WHERE ar.status = 'ABSENT') AS absent,
                       count(*) FILTER (WHERE ar.status = 'LATE') AS late, count(*) FILTER (WHERE ar.status = 'EXCUSED') AS excused, count(*) AS total
                FROM attendance_record ar JOIN attendance_session s ON s.id = ar.session_id
                JOIN academic_year ay ON ay.is_current AND s.session_date BETWEEN ay.start_date AND ay.end_date WHERE ar.student_id = ?""")
                .param(studentId).query().singleRow();
        long attended = ((Number) overall.get("attended")).longValue(), total = ((Number) overall.get("total")).longValue(),
                excused = ((Number) overall.get("excused")).longValue();
        long mAttended = rows.stream().filter(r -> Set.of("PRESENT", "LATE").contains(r.get("status"))).count();
        long mExcused = rows.stream().filter(r -> "EXCUSED".equals(r.get("status"))).count();
        return Map.of("records", rows, "month", month.toString(),
                "monthPercentage", percentage(mAttended, rows.size() - mExcused),
                "yearPercentage", percentage(attended, total - excused), "sessions", total, "attended", attended,
                "absent", overall.get("absent"), "late", overall.get("late"), "excused", excused);
    }

    public List<Map<String, Object>> sectionReport(LocalDate from, LocalDate to) {
        Auth.require("attendance.read");
        var f = access.filter("attendance.read");
        return f.bind(jdbc.sql("""
                SELECT sec.id AS "sectionId", cg.name || ' ' || sec.name AS "section",
                       count(*) FILTER (WHERE ar.status IN ('PRESENT','LATE')) AS attended, count(*) FILTER (WHERE ar.status = 'ABSENT') AS absent,
                       count(*) FILTER (WHERE ar.status = 'EXCUSED') AS excused, count(*) AS total, count(DISTINCT s2.id) AS sessions
                FROM attendance_record ar JOIN attendance_session s2 ON s2.id = ar.session_id JOIN student s ON s.id = ar.student_id
                JOIN section sec ON sec.id = s2.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                WHERE s2.session_date BETWEEN :from AND :to AND\s""" + f.sql() + """
                 \sGROUP BY sec.id, cg.name, sec.name ORDER BY cg.name, sec.name""").param("from", from).param("to", to))
                .query().listOfRows().stream().peek(r -> r.put("percentage", percentage(((Number) r.get("attended")).longValue(),
                        ((Number) r.get("total")).longValue() - ((Number) r.get("excused")).longValue()))).toList();
    }

    public List<Map<String, Object>> lowAttendance(double threshold) {
        var f = access.filter("attendance.read");
        return f.bind(jdbc.sql("""
                SELECT s.id, s.first_name || ' ' || s.last_name AS name, cg.name || ' ' || sec.name AS section,
                       round(100.0 * count(*) FILTER (WHERE ar.status IN ('PRESENT','LATE')) / nullif(count(*) FILTER (WHERE ar.status <> 'EXCUSED'), 0), 1) AS percentage
                FROM attendance_record ar JOIN student s ON s.id = ar.student_id JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE'
                JOIN section sec ON sec.id = en.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                WHERE\s""" + f.sql() + """
                 \sGROUP BY s.id, cg.name, sec.name HAVING 100.0 * count(*) FILTER (WHERE ar.status IN ('PRESENT','LATE')) / nullif(count(*) FILTER (WHERE ar.status <> 'EXCUSED'), 0) < :th
                ORDER BY percentage LIMIT 50""").param("th", threshold)).query().listOfRows();
    }

    public List<Map<String, Object>> pendingForTeacher(LocalDate date) {
        var u = Auth.user();
        if (u.employeeId() == null) return List.of();
        int dow = date.getDayOfWeek().getValue();
        return jdbc.sql("""
                SELECT t.id AS "slotId", t.section_id AS "sectionId", cg.name || ' ' || sec.name AS section, sub.name AS subject, sub.id AS "subjectId",
                       t.period_no AS period, to_char(t.start_time, 'HH24:MI') AS start, to_char(t.end_time, 'HH24:MI') AS "end", t.room,
                       (SELECT count(*) FROM enrolment en WHERE en.section_id = sec.id AND en.status = 'ACTIVE') AS students,
                       EXISTS (SELECT 1 FROM attendance_session a WHERE a.section_id = t.section_id AND a.session_date = ? AND a.period_no = t.period_no) AS marked
                FROM timetable_slot t JOIN section sec ON sec.id = t.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                JOIN subject sub ON sub.id = t.subject_id WHERE t.employee_id = ? AND t.day_of_week = ? ORDER BY t.period_no""")
                .params(date, u.employeeId(), dow).query().listOfRows();
    }

    private ZoneId zone() {
        return ZoneId.of(jdbc.sql("SELECT timezone FROM institution").query(String.class).optional().orElse("Asia/Kolkata"));
    }
}
