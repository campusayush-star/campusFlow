package com.campusflow.examination;

import com.campusflow.audit.AuditService;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import com.campusflow.student.StudentAccess;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/** Examination lifecycle: SCHEDULED → MARKS_ENTRY → UNDER_APPROVAL → APPROVED → PUBLISHED. */
@Service
public class ExamService {
    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public ExamService(JdbcClient jdbc, StudentAccess access, AuditService audit, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.access = access;
        this.audit = audit;
        this.events = events;
    }

    public record PaperInput(UUID subjectId, LocalDate examDate, LocalTime startTime, int durationMinutes, BigDecimal maxMarks, BigDecimal passMarks,
                             String component, String room, UUID invigilatorEmployeeId) {}
    public record ExamInput(String name, String examType, UUID classGroupId, UUID gradingSchemeId, LocalDate startDate, LocalDate endDate, List<PaperInput> papers) {}
    public record MarkInput(UUID studentId, BigDecimal marks, boolean absent, String remarks) {}

    public List<Map<String, Object>> list() {
        Auth.require("academic.read");
        return jdbc.sql("""
                SELECT x.id, x.name, x.exam_type AS type, x.status, x.start_date AS "startDate", x.end_date AS "endDate", cg.name AS "className",
                       gs.name AS "gradingScheme", (SELECT count(*) FROM exam_paper p WHERE p.exam_id = x.id) AS papers,
                       (SELECT count(*) FROM exam_mark m JOIN exam_paper p ON p.id = m.exam_paper_id WHERE p.exam_id = x.id) AS "marksEntered",
                       (SELECT count(*) FROM exam_mark m JOIN exam_paper p ON p.id = m.exam_paper_id WHERE p.exam_id = x.id AND m.status = 'SUBMITTED') AS "marksSubmitted"
                FROM exam x JOIN class_group cg ON cg.id = x.class_group_id JOIN grading_scheme gs ON gs.id = x.grading_scheme_id
                ORDER BY x.start_date DESC""").query().listOfRows();
    }

    public Map<String, Object> detail(UUID examId) {
        Auth.require("academic.read");
        Map<String, Object> x = new LinkedHashMap<>(jdbc.sql("SELECT id, name, exam_type AS type, status, start_date AS \"startDate\", end_date AS \"endDate\", class_group_id AS \"classGroupId\" FROM exam WHERE id = ?")
                .param(examId).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Exam")));
        x.put("papers", jdbc.sql("""
                SELECT p.id, sub.name AS subject, sub.id AS "subjectId", p.exam_date AS "examDate", to_char(p.start_time, 'HH24:MI') AS "startTime",
                       p.duration_minutes AS duration, p.max_marks AS "maxMarks", p.pass_marks AS "passMarks", p.component, p.room,
                       e.first_name || ' ' || e.last_name AS invigilator,
                       (SELECT count(*) FROM exam_mark m WHERE m.exam_paper_id = p.id) AS entered,
                       (SELECT count(*) FROM exam_mark m WHERE m.exam_paper_id = p.id AND m.status IN ('SUBMITTED','APPROVED')) AS submitted
                FROM exam_paper p JOIN subject sub ON sub.id = p.subject_id LEFT JOIN employee e ON e.id = p.invigilator_employee_id
                WHERE p.exam_id = ? ORDER BY p.exam_date, p.start_time""").param(examId).query().listOfRows());
        return x;
    }

    @Transactional
    public UUID create(ExamInput in) {
        Auth.require("exam.manage");
        UUID inst = TenantContext.requireInstitutionId();
        UUID year = jdbc.sql("SELECT id FROM academic_year WHERE is_current").query(UUID.class).single();
        UUID id = jdbc.sql("""
                INSERT INTO exam (institution_id, academic_year_id, class_group_id, grading_scheme_id, name, exam_type, start_date, end_date)
                VALUES (?,?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, year, in.classGroupId(), in.gradingSchemeId(), in.name(), in.examType() == null ? "TERM" : in.examType(), in.startDate(), in.endDate())
                .query(UUID.class).single();
        for (PaperInput p : in.papers()) {
            if (p.passMarks().compareTo(p.maxMarks()) > 0) throw ApiException.badRequest("Pass marks cannot exceed maximum marks");
            jdbc.sql("""
                    INSERT INTO exam_paper (institution_id, exam_id, subject_id, exam_date, start_time, duration_minutes, max_marks, pass_marks, component, room, invigilator_employee_id)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?)""")
                    .params(inst, id, p.subjectId(), p.examDate(), p.startTime(), p.durationMinutes(), p.maxMarks(), p.passMarks(),
                            p.component() == null ? "THEORY" : p.component(), p.room(), p.invigilatorEmployeeId()).update();
        }
        audit.record("EXAM_CREATED", "exam", id, null, Map.of("name", in.name(), "papers", in.papers().size()));
        return id;
    }

    /** Marks sheet for one paper and one section. Teachers may only open subjects they teach in that section. */
    public Map<String, Object> marksSheet(UUID paperId, UUID sectionId) {
        assertCanEnter(paperId, sectionId);
        var paper = jdbc.sql("""
                SELECT p.id, p.max_marks AS "maxMarks", p.pass_marks AS "passMarks", sub.name AS subject, x.name AS exam, x.status AS "examStatus"
                FROM exam_paper p JOIN exam x ON x.id = p.exam_id JOIN subject sub ON sub.id = p.subject_id WHERE p.id = ?""").param(paperId).query().singleRow();
        Map<String, Object> out = new LinkedHashMap<>(paper);
        out.put("rows", jdbc.sql("""
                SELECT s.id AS "studentId", s.first_name || ' ' || s.last_name AS student, en.roll_no AS "rollNo", m.marks_obtained AS marks,
                       m.is_absent AS absent, m.remarks, coalesce(m.status, 'NOT_ENTERED') AS status
                FROM enrolment en JOIN student s ON s.id = en.student_id LEFT JOIN exam_mark m ON m.student_id = s.id AND m.exam_paper_id = ?
                WHERE en.section_id = ? AND en.status = 'ACTIVE' ORDER BY en.roll_no""").params(paperId, sectionId).query().listOfRows());
        return out;
    }

    private void assertCanEnter(UUID paperId, UUID sectionId) {
        AccessScope scope = Auth.require("marks.enter");
        if (scope == AccessScope.ALL) return;
        Long n = jdbc.sql("""
                SELECT count(*) FROM exam_paper p JOIN teaching_assignment ta ON ta.subject_id = p.subject_id
                WHERE p.id = ? AND ta.section_id = ? AND ta.employee_id = ?""").params(paperId, sectionId, Auth.user().employeeId()).query(Long.class).single();
        if (n == 0) throw ApiException.forbidden("You do not teach this subject in this section");
    }

    @Transactional
    public int saveMarks(UUID paperId, UUID sectionId, List<MarkInput> marks, boolean submit) {
        assertCanEnter(paperId, sectionId);
        var p = jdbc.sql("SELECT p.max_marks, x.status FROM exam_paper p JOIN exam x ON x.id = p.exam_id WHERE p.id = ?").param(paperId).query().singleRow();
        if (Set.of("APPROVED", "PUBLISHED").contains(p.get("status"))) throw ApiException.conflict("Marks are locked after approval");
        BigDecimal max = (BigDecimal) p.get("max_marks");
        Set<UUID> roster = new HashSet<>(jdbc.sql("SELECT student_id FROM enrolment WHERE section_id = ? AND status = 'ACTIVE'").param(sectionId).query(UUID.class).list());
        UUID inst = TenantContext.requireInstitutionId();
        int n = 0;
        for (MarkInput m : marks) {
            if (!roster.contains(m.studentId())) throw ApiException.badRequest("Student is not in this section");
            if (!m.absent() && (m.marks() == null || m.marks().signum() < 0 || m.marks().compareTo(max) > 0)) {
                throw ApiException.badRequest("Marks must be between 0 and " + max);
            }
            var before = jdbc.sql("SELECT marks_obtained, status FROM exam_mark WHERE exam_paper_id = ? AND student_id = ?").params(paperId, m.studentId())
                    .query().listOfRows().stream().findFirst().orElse(null);
            if (before != null && "APPROVED".equals(before.get("status"))) throw ApiException.conflict("Approved marks cannot be edited");
            jdbc.sql("""
                    INSERT INTO exam_mark (institution_id, exam_paper_id, student_id, marks_obtained, is_absent, remarks, status, entered_by)
                    VALUES (?,?,?,?,?,?,?,?) ON CONFLICT (exam_paper_id, student_id) DO UPDATE SET marks_obtained = EXCLUDED.marks_obtained,
                    is_absent = EXCLUDED.is_absent, remarks = EXCLUDED.remarks, status = EXCLUDED.status, entered_by = EXCLUDED.entered_by, updated_at = now()""")
                    .params(inst, paperId, m.studentId(), m.absent() ? null : m.marks(), m.absent(), m.remarks(), submit ? "SUBMITTED" : "DRAFT", Auth.user().userId()).update();
            if (before != null && !Objects.equals(String.valueOf(before.get("marks_obtained")), String.valueOf(m.marks()))) {
                audit.record("MARKS_CHANGED", "exam_mark", paperId + ":" + m.studentId(), Map.of("marks", String.valueOf(before.get("marks_obtained"))),
                        Map.of("marks", String.valueOf(m.marks())));
            }
            n++;
        }
        jdbc.sql("UPDATE exam SET status = CASE WHEN status = 'SCHEDULED' THEN 'MARKS_ENTRY' ELSE status END WHERE id = (SELECT exam_id FROM exam_paper WHERE id = ?)")
                .param(paperId).update();
        if (submit) audit.record("MARKS_SUBMITTED", "exam_paper", paperId, null, Map.of("sectionId", sectionId, "count", n));
        return n;
    }

    @Transactional
    public void approve(UUID examId) {
        Auth.require("marks.approve");
        Long pending = jdbc.sql("""
                SELECT count(*) FROM exam_paper p JOIN exam x ON x.id = p.exam_id JOIN section sec ON sec.class_group_id = x.class_group_id AND sec.academic_year_id = x.academic_year_id
                JOIN enrolment en ON en.section_id = sec.id AND en.status = 'ACTIVE'
                LEFT JOIN exam_mark m ON m.exam_paper_id = p.id AND m.student_id = en.student_id
                WHERE p.exam_id = ? AND (m.id IS NULL OR m.status = 'DRAFT')""").param(examId).query(Long.class).single();
        if (pending > 0) throw ApiException.conflict(pending + " mark entries are missing or not yet submitted by faculty");
        jdbc.sql("UPDATE exam_mark SET status = 'APPROVED' WHERE exam_paper_id IN (SELECT id FROM exam_paper WHERE exam_id = ?)").param(examId).update();
        jdbc.sql("UPDATE exam SET status = 'APPROVED' WHERE id = ?").param(examId).update();
        audit.record("MARKS_APPROVED", "exam", examId, null, null);
    }

    /** Calculates totals, grades, pass/fail and section ranks, then publishes. */
    @Transactional
    public Map<String, Object> publish(UUID examId) {
        Auth.require("results.publish");
        var x = jdbc.sql("SELECT name, status, grading_scheme_id FROM exam WHERE id = ? FOR UPDATE").param(examId).query().singleRow();
        if (!"APPROVED".equals(x.get("status"))) throw ApiException.conflict("Results can be published only after marks are approved");
        List<GradeCalculator.Band> bands = jdbc.sql("SELECT min_percent, max_percent, grade, grade_point FROM grade_band WHERE grading_scheme_id = ?")
                .param(x.get("grading_scheme_id")).query((rs, i) -> new GradeCalculator.Band(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getString(3), rs.getBigDecimal(4))).list();
        UUID inst = TenantContext.requireInstitutionId();
        jdbc.sql("DELETE FROM exam_result WHERE exam_id = ?").param(examId).update();
        var totals = jdbc.sql("""
                SELECT m.student_id, en.section_id, sum(coalesce(m.marks_obtained, 0)) AS obtained, sum(p.max_marks) AS max,
                       bool_or(NOT m.is_absent AND m.marks_obtained < p.pass_marks) AS failed, bool_and(m.is_absent) AS all_absent
                FROM exam_mark m JOIN exam_paper p ON p.id = m.exam_paper_id JOIN enrolment en ON en.student_id = m.student_id AND en.status = 'ACTIVE'
                WHERE p.exam_id = ? GROUP BY m.student_id, en.section_id""").param(examId).query().listOfRows();
        List<UUID> students = new ArrayList<>();
        for (var t : totals) {
            BigDecimal pct = GradeCalculator.percentage((BigDecimal) t.get("obtained"), (BigDecimal) t.get("max"));
            var g = GradeCalculator.grade(pct, bands);
            String status = Boolean.TRUE.equals(t.get("all_absent")) ? "ABSENT" : Boolean.TRUE.equals(t.get("failed")) ? "FAIL" : "PASS";
            jdbc.sql("""
                    INSERT INTO exam_result (institution_id, exam_id, student_id, section_id, total_obtained, total_max, percentage, grade, grade_point, result_status)
                    VALUES (?,?,?,?,?,?,?,?,?,?)""")
                    .params(inst, examId, t.get("student_id"), t.get("section_id"), t.get("obtained"), t.get("max"), pct, g.grade(), g.gradePoint(), status).update();
            students.add((UUID) t.get("student_id"));
        }
        jdbc.sql("""
                UPDATE exam_result r SET section_rank = ranked.rnk FROM (
                    SELECT id, rank() OVER (PARTITION BY section_id ORDER BY percentage DESC) AS rnk FROM exam_result WHERE exam_id = ?) ranked
                WHERE r.id = ranked.id""").param(examId).update();
        jdbc.sql("UPDATE exam SET status = 'PUBLISHED', published_at = now(), published_by = ? WHERE id = ?").params(Auth.user().userId(), examId).update();
        audit.record("RESULTS_PUBLISHED", "exam", examId, null, Map.of("students", students.size()));
        events.publishEvent(new DomainEvents.ResultPublished(inst, examId, (String) x.get("name"), students));
        return Map.of("published", students.size());
    }

    /** Published results only; scoped to OWN / CHILDREN / ASSIGNED / ALL. */
    public List<Map<String, Object>> studentResults(UUID studentId) {
        access.assertAccess("results.read", studentId);
        var results = jdbc.sql("""
                SELECT r.exam_id AS "examId", x.name AS exam, x.exam_type AS type, x.published_at AS "publishedAt", r.total_obtained AS obtained, r.total_max AS max,
                       r.percentage, r.grade, r.grade_point AS "gradePoint", r.result_status AS status, r.section_rank AS rank,
                       (SELECT count(*) FROM exam_result r2 WHERE r2.exam_id = r.exam_id AND r2.section_id = r.section_id) AS "classSize"
                FROM exam_result r JOIN exam x ON x.id = r.exam_id WHERE r.student_id = ? AND x.status = 'PUBLISHED' ORDER BY x.start_date DESC""")
                .param(studentId).query().listOfRows();
        for (var r : results) {
            r.put("subjects", jdbc.sql("""
                    SELECT sub.name AS subject, p.component, m.marks_obtained AS marks, p.max_marks AS max, p.pass_marks AS pass, m.is_absent AS absent, m.remarks
                    FROM exam_mark m JOIN exam_paper p ON p.id = m.exam_paper_id JOIN subject sub ON sub.id = p.subject_id
                    WHERE p.exam_id = ? AND m.student_id = ? ORDER BY sub.name""").params(r.get("examId"), studentId).query().listOfRows());
        }
        return results;
    }

    public Map<String, Object> analysis(UUID examId) {
        Auth.require("results.read");
        if (Auth.user().scope("results.read") != AccessScope.ALL) throw ApiException.forbidden("Merit lists are restricted");
        return Map.of(
                "merit", jdbc.sql("""
                        SELECT s.first_name || ' ' || s.last_name AS student, cg.name || ' ' || sec.name AS section, r.percentage, r.grade, r.section_rank AS rank, r.result_status AS status
                        FROM exam_result r JOIN student s ON s.id = r.student_id JOIN section sec ON sec.id = r.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                        WHERE r.exam_id = ? ORDER BY r.percentage DESC LIMIT 50""").param(examId).query().listOfRows(),
                "subjects", jdbc.sql("""
                        SELECT sub.name AS subject, round(avg(100.0 * m.marks_obtained / p.max_marks), 1) AS average,
                               count(*) FILTER (WHERE m.marks_obtained < p.pass_marks) AS failed, count(*) AS students
                        FROM exam_mark m JOIN exam_paper p ON p.id = m.exam_paper_id JOIN subject sub ON sub.id = p.subject_id
                        WHERE p.exam_id = ? AND NOT m.is_absent GROUP BY sub.name ORDER BY sub.name""").param(examId).query().listOfRows(),
                "grades", jdbc.sql("SELECT grade, count(*) AS count FROM exam_result WHERE exam_id = ? GROUP BY grade ORDER BY grade").param(examId).query().listOfRows());
    }

    public List<Map<String, Object>> gradingSchemes() {
        return jdbc.sql("""
                SELECT g.id, g.name, g.scheme_type AS type,
                  (SELECT json_agg(json_build_object('grade', b.grade, 'min', b.min_percent, 'max', b.max_percent, 'point', b.grade_point) ORDER BY b.min_percent DESC)
                     FROM grade_band b WHERE b.grading_scheme_id = g.id) AS bands
                FROM grading_scheme g ORDER BY g.name""").query().listOfRows();
    }

    /** Teacher's exam papers needing marks. */
    public List<Map<String, Object>> myMarking() {
        var u = Auth.user();
        if (u.employeeId() == null) return List.of();
        return jdbc.sql("""
                SELECT p.id AS "paperId", x.name AS exam, sub.name AS subject, sec.id AS "sectionId", cg.name || ' ' || sec.name AS section, p.exam_date AS "examDate",
                       (SELECT count(*) FROM enrolment en WHERE en.section_id = sec.id AND en.status = 'ACTIVE') AS students,
                       (SELECT count(*) FROM exam_mark m JOIN enrolment en ON en.student_id = m.student_id AND en.section_id = sec.id WHERE m.exam_paper_id = p.id AND m.status <> 'DRAFT') AS submitted
                FROM exam_paper p JOIN exam x ON x.id = p.exam_id JOIN subject sub ON sub.id = p.subject_id
                JOIN section sec ON sec.class_group_id = x.class_group_id AND sec.academic_year_id = x.academic_year_id
                JOIN class_group cg ON cg.id = sec.class_group_id
                JOIN teaching_assignment ta ON ta.section_id = sec.id AND ta.subject_id = p.subject_id AND ta.employee_id = ?
                WHERE x.status IN ('SCHEDULED','MARKS_ENTRY','UNDER_APPROVAL') ORDER BY p.exam_date""").param(u.employeeId()).query().listOfRows();
    }
}
