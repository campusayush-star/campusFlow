package com.campusflow.learning;

import com.campusflow.audit.AuditService;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.storage.FileService;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import com.campusflow.student.StudentAccess;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/** Syllabus tracking, study materials and assignments (create → submit → evaluate → publish). */
@Service
public class LearningService {
    private static final Set<String> MATERIAL_EXT = Set.of("pdf", "docx", "pptx", "xlsx", "png", "jpg", "jpeg", "mp4", "txt");
    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final FileService files;
    private final AuditService audit;

    public LearningService(JdbcClient jdbc, StudentAccess access, FileService files, AuditService audit) {
        this.jdbc = jdbc;
        this.access = access;
        this.files = files;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ syllabus
    public List<Map<String, Object>> syllabus(UUID sectionId, UUID subjectId) {
        Auth.require("academic.read");
        return jdbc.sql("""
                SELECT t.id, t.unit_no AS unit, t.chapter, t.topic, t.session_type AS "sessionType", t.planned_date AS "plannedDate",
                       t.completed_date AS "completedDate", t.status, t.objectives
                FROM syllabus_topic t WHERE t.section_id = ? AND t.subject_id = ? ORDER BY t.unit_no, t.planned_date NULLS LAST""")
                .params(sectionId, subjectId).query().listOfRows();
    }

    @Transactional
    public void updateTopic(UUID topicId, String status, LocalDate completedDate) {
        var t = jdbc.sql("SELECT section_id FROM syllabus_topic WHERE id = ?").param(topicId).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Topic"));
        access.assertSectionAccess("syllabus.manage", t);
        if (!Set.of("PENDING", "IN_PROGRESS", "COMPLETED").contains(status)) throw ApiException.badRequest("Invalid status");
        jdbc.sql("UPDATE syllabus_topic SET status = ?, completed_date = ?, updated_by = ? WHERE id = ?")
                .params(status, "COMPLETED".equals(status) ? (completedDate == null ? LocalDate.now() : completedDate) : null, Auth.user().userId(), topicId).update();
    }

    @Transactional
    public UUID addTopic(UUID sectionId, UUID subjectId, int unit, String chapter, String topic, String type, LocalDate planned, String objectives) {
        access.assertSectionAccess("syllabus.manage", sectionId);
        return jdbc.sql("""
                INSERT INTO syllabus_topic (institution_id, section_id, subject_id, unit_no, chapter, topic, session_type, planned_date, objectives, updated_by)
                VALUES (?,?,?,?,?,?,?,?,?,?) RETURNING id""")
                .params(TenantContext.requireInstitutionId(), sectionId, subjectId, unit, chapter, topic, type == null ? "LECTURE" : type, planned, objectives,
                        Auth.user().userId()).query(UUID.class).single();
    }

    /** Completion across departments/sections for leadership. */
    public List<Map<String, Object>> syllabusProgress() {
        Auth.require("academic.read");
        boolean mine = Auth.user().scope("syllabus.manage") == AccessScope.ASSIGNED;
        return jdbc.sql("""
                SELECT cg.name || ' ' || sec.name AS section, sub.name AS subject, sec.id AS "sectionId", sub.id AS "subjectId",
                       (SELECT e.first_name || ' ' || e.last_name FROM teaching_assignment ta JOIN employee e ON e.id = ta.employee_id
                          WHERE ta.section_id = sec.id AND ta.subject_id = sub.id LIMIT 1) AS teacher,
                       count(*) AS topics, count(*) FILTER (WHERE t.status = 'COMPLETED') AS completed,
                       count(*) FILTER (WHERE t.status <> 'COMPLETED' AND t.planned_date < current_date) AS overdue,
                       round(100.0 * count(*) FILTER (WHERE t.status = 'COMPLETED') / count(*), 1) AS percentage
                FROM syllabus_topic t JOIN section sec ON sec.id = t.section_id JOIN class_group cg ON cg.id = sec.class_group_id JOIN subject sub ON sub.id = t.subject_id
                WHERE (NOT :mine OR EXISTS (SELECT 1 FROM teaching_assignment ta WHERE ta.section_id = sec.id AND ta.subject_id = sub.id AND ta.employee_id = :emp))
                GROUP BY cg.name, sec.name, sec.id, sub.name, sub.id ORDER BY cg.name, sec.name, sub.name""")
                .param("mine", mine).param("emp", Auth.user().employeeId()).query().listOfRows();
    }

    // ------------------------------------------------------------------ materials
    @Transactional
    public UUID uploadMaterial(UUID sectionId, UUID subjectId, String title, String description, String type, MultipartFile file, String url, List<UUID> students) {
        access.assertSectionAccess("material.manage", sectionId);
        UUID docId = null;
        if (file != null && !file.isEmpty()) docId = files.store(file, "MATERIAL", sectionId, "STUDY_MATERIAL", MATERIAL_EXT).documentId();
        else if (url == null || !url.matches("^https://.+")) throw ApiException.badRequest("Attach a file or an https link");
        UUID id = jdbc.sql("""
                INSERT INTO study_material (institution_id, section_id, subject_id, title, description, material_type, document_id, external_url, target_student_ids, uploaded_by)
                VALUES (?,?,?,?,?,?,?,?,CAST(? AS uuid[]),?) RETURNING id""")
                .params(TenantContext.requireInstitutionId(), sectionId, subjectId, title, description, type == null ? "OTHER" : type, docId, url,
                        students == null || students.isEmpty() ? null : com.campusflow.common.util.SqlArrays.uuids(students), Auth.user().userId()).query(UUID.class).single();
        audit.record("MATERIAL_PUBLISHED", "study_material", id, null, Map.of("title", title, "sectionId", sectionId));
        return id;
    }

    /** Students see only materials for their section (and, if targeted, only those naming them). */
    public List<Map<String, Object>> materials(UUID sectionId, UUID subjectId) {
        var u = Auth.user();
        UUID studentId = u.studentId();
        if (studentId == null && u.guardianId() == null) {
            if (sectionId == null) throw ApiException.badRequest("Choose a section");
            access.assertSectionAccess("material.manage", sectionId);
        } else {
            UUID sid = studentId;
            if (sid == null) throw ApiException.badRequest("Choose a child");
            sectionId = jdbc.sql("SELECT section_id FROM enrolment WHERE student_id = ? AND status = 'ACTIVE'").param(sid).query(UUID.class).optional().orElse(null);
            if (sectionId == null) return List.of();
        }
        return jdbc.sql("""
                SELECT m.id, m.title, m.description, m.material_type AS type, m.external_url AS url, m.published_at AS "publishedAt", sub.name AS subject,
                       d.object_key AS key, d.file_name AS "fileName", d.size_bytes AS size, u.full_name AS "uploadedBy"
                FROM study_material m JOIN subject sub ON sub.id = m.subject_id LEFT JOIN document_object d ON d.id = m.document_id LEFT JOIN app_user u ON u.id = m.uploaded_by
                WHERE m.section_id = :sec AND (CAST(:sub AS uuid) IS NULL OR m.subject_id = :sub)
                  AND (CAST(:stu AS uuid) IS NULL OR m.target_student_ids IS NULL OR CAST(:stu AS uuid) = ANY(m.target_student_ids))
                ORDER BY m.published_at DESC""").param("sec", sectionId).param("sub", subjectId).param("stu", studentId)
                .query().listOfRows().stream().peek(r -> { String k = (String) r.remove("key"); if (k != null) r.put("fileUrl", files.signedUrl(k)); }).toList();
    }

    // ---------------------------------------------------------------- assignments
    public record AssignmentInput(UUID sectionId, UUID subjectId, String title, String instructions, BigDecimal maxMarks, OffsetDateTime dueAt,
                                  boolean allowLate, List<Map<String, Object>> rubric) {}

    @Transactional
    public UUID createAssignment(AssignmentInput in) {
        access.assertSectionAccess("assignment.manage", in.sectionId());
        UUID emp = Auth.user().employeeId();
        if (emp == null) throw ApiException.forbidden("Only faculty can create assignments");
        if (in.dueAt() == null || in.dueAt().isBefore(OffsetDateTime.now())) throw ApiException.badRequest("The deadline must be in the future");
        if (in.maxMarks() == null || in.maxMarks().signum() <= 0) throw ApiException.badRequest("Maximum marks must be positive");
        UUID id = jdbc.sql("""
                INSERT INTO assignment (institution_id, section_id, subject_id, employee_id, title, instructions, max_marks, due_at, allow_late, rubric)
                VALUES (?,?,?,?,?,?,?,?,?,?::jsonb) RETURNING id""")
                .params(TenantContext.requireInstitutionId(), in.sectionId(), in.subjectId(), emp, in.title(), in.instructions(), in.maxMarks(), in.dueAt(),
                        in.allowLate(), new tools.jackson.databind.json.JsonMapper().writeValueAsString(in.rubric() == null ? List.of() : in.rubric()))
                .query(UUID.class).single();
        audit.record("ASSIGNMENT_CREATED", "assignment", id, null, Map.of("title", in.title()));
        return id;
    }

    public List<Map<String, Object>> assignments(UUID sectionId) {
        var u = Auth.user();
        if (u.studentId() != null || u.guardianId() != null) {
            throw ApiException.badRequest("Use the student assignments endpoint");
        }
        AccessScope scope = Auth.require("assignment.manage");
        return jdbc.sql("""
                SELECT a.id, a.title, a.max_marks AS "maxMarks", a.due_at AS "dueAt", a.status, a.results_published AS "resultsPublished",
                       cg.name || ' ' || sec.name AS section, sub.name AS subject,
                       (SELECT count(*) FROM enrolment en WHERE en.section_id = a.section_id AND en.status = 'ACTIVE') AS students,
                       (SELECT count(*) FROM assignment_submission s WHERE s.assignment_id = a.id) AS submitted,
                       (SELECT count(*) FROM assignment_submission s WHERE s.assignment_id = a.id AND s.status = 'EVALUATED') AS evaluated,
                       (SELECT count(*) FROM assignment_submission s WHERE s.assignment_id = a.id AND s.is_late) AS late
                FROM assignment a JOIN section sec ON sec.id = a.section_id JOIN class_group cg ON cg.id = sec.class_group_id JOIN subject sub ON sub.id = a.subject_id
                WHERE (CAST(:sec AS uuid) IS NULL OR a.section_id = :sec) AND (:all OR a.employee_id = :emp) ORDER BY a.due_at DESC""")
                .param("sec", sectionId).param("all", scope == AccessScope.ALL).param("emp", u.employeeId()).query().listOfRows();
    }

    public Map<String, Object> assignmentDetail(UUID id) {
        var a = jdbc.sql("""
                SELECT a.id, a.section_id AS "sectionId", a.title, a.instructions, a.max_marks AS "maxMarks", a.due_at AS "dueAt", a.allow_late AS "allowLate",
                       a.rubric AS rubric, a.status, a.results_published AS "resultsPublished", sub.name AS subject, cg.name || ' ' || sec.name AS section
                FROM assignment a JOIN subject sub ON sub.id = a.subject_id JOIN section sec ON sec.id = a.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                WHERE a.id = ?""").param(id).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Assignment"));
        access.assertSectionAccess("assignment.manage", (UUID) a.get("sectionId"));
        Map<String, Object> out = new LinkedHashMap<>(a);
        out.put("submissions", jdbc.sql("""
                SELECT s.id AS "studentId", s.first_name || ' ' || s.last_name AS student, en.roll_no AS "rollNo", sub.id, sub.submitted_at AS "submittedAt",
                       sub.text_answer AS "textAnswer", sub.is_late AS late, coalesce(sub.status, 'NOT_STARTED') AS status, sub.marks, sub.feedback, d.object_key AS key, d.file_name AS "fileName"
                FROM enrolment en JOIN student s ON s.id = en.student_id
                LEFT JOIN assignment_submission sub ON sub.student_id = s.id AND sub.assignment_id = ?
                LEFT JOIN document_object d ON d.id = sub.document_id WHERE en.section_id = ? AND en.status = 'ACTIVE' ORDER BY en.roll_no""")
                .params(id, a.get("sectionId")).query().listOfRows().stream().peek(r -> { String k = (String) r.remove("key"); if (k != null) r.put("fileUrl", files.signedUrl(k)); }).toList());
        return out;
    }

    /** Student view: status per assignment; marks only after the teacher publishes results. */
    public List<Map<String, Object>> studentAssignments(UUID studentId) {
        access.assertAccess("academic.read", studentId);
        return jdbc.sql("""
                SELECT a.id, a.title, a.instructions, sub.name AS subject, a.max_marks AS "maxMarks", a.due_at AS "dueAt", a.allow_late AS "allowLate",
                       coalesce(s.status, CASE WHEN a.due_at < now() THEN 'MISSED' ELSE 'NOT_STARTED' END) AS status, s.submitted_at AS "submittedAt",
                       s.is_late AS late, CASE WHEN a.results_published THEN s.marks END AS marks, CASE WHEN a.results_published THEN s.feedback END AS feedback,
                       e.first_name || ' ' || e.last_name AS teacher
                FROM assignment a JOIN enrolment en ON en.section_id = a.section_id AND en.student_id = :stu AND en.status = 'ACTIVE'
                JOIN subject sub ON sub.id = a.subject_id JOIN employee e ON e.id = a.employee_id
                LEFT JOIN assignment_submission s ON s.assignment_id = a.id AND s.student_id = :stu WHERE a.status <> 'DRAFT' ORDER BY a.due_at DESC""")
                .param("stu", studentId).query().listOfRows();
    }

    @Transactional
    public Map<String, Object> submit(UUID assignmentId, String text, MultipartFile file) {
        Auth.require("assignment.submit");
        UUID studentId = Optional.ofNullable(Auth.user().studentId()).orElseThrow(() -> ApiException.forbidden("Only students can submit"));
        var a = jdbc.sql("""
                SELECT a.due_at, a.allow_late, a.status FROM assignment a JOIN enrolment en ON en.section_id = a.section_id AND en.student_id = ? AND en.status = 'ACTIVE'
                WHERE a.id = ?""").params(studentId, assignmentId).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Assignment"));
        boolean late = com.campusflow.common.util.Times.odt(a.get("due_at")).isBefore(OffsetDateTime.now());
        if (late && !Boolean.TRUE.equals(a.get("allow_late"))) throw ApiException.conflict("The deadline has passed and late submissions are not accepted");
        if ("CLOSED".equals(a.get("status"))) throw ApiException.conflict("This assignment is closed");
        var existing = jdbc.sql("SELECT status FROM assignment_submission WHERE assignment_id = ? AND student_id = ?").params(assignmentId, studentId)
                .query(String.class).optional();
        if (existing.isPresent() && !"RESUBMISSION_REQUIRED".equals(existing.get())) throw ApiException.conflict("You have already submitted this assignment");
        if ((text == null || text.isBlank()) && (file == null || file.isEmpty())) throw ApiException.badRequest("Write an answer or attach a file");
        UUID docId = file == null || file.isEmpty() ? null : files.store(file, "SUBMISSION", assignmentId, "ASSIGNMENT_SUBMISSION", Set.of("pdf", "docx", "pptx", "png", "jpg", "jpeg", "txt")).documentId();
        jdbc.sql("""
                INSERT INTO assignment_submission (institution_id, assignment_id, student_id, text_answer, document_id, is_late, status)
                VALUES (?,?,?,?,?,?,?) ON CONFLICT (assignment_id, student_id) DO UPDATE SET text_answer = EXCLUDED.text_answer, document_id = EXCLUDED.document_id,
                  submitted_at = now(), is_late = EXCLUDED.is_late, status = EXCLUDED.status, marks = NULL, feedback = NULL""")
                .params(TenantContext.requireInstitutionId(), assignmentId, studentId, text, docId, late, late ? "LATE" : "SUBMITTED").update();
        return Map.of("status", late ? "LATE" : "SUBMITTED");
    }

    @Transactional
    public void evaluate(UUID submissionId, BigDecimal marks, String feedback, boolean requestResubmission) {
        var s = jdbc.sql("""
                SELECT a.section_id, a.max_marks, sub.marks FROM assignment_submission sub JOIN assignment a ON a.id = sub.assignment_id WHERE sub.id = ?""")
                .param(submissionId).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Submission"));
        access.assertSectionAccess("assignment.manage", (UUID) s.get("section_id"));
        if (!requestResubmission && (marks == null || marks.signum() < 0 || marks.compareTo((BigDecimal) s.get("max_marks")) > 0)) {
            throw ApiException.badRequest("Marks must be between 0 and " + s.get("max_marks"));
        }
        jdbc.sql("UPDATE assignment_submission SET marks = ?, feedback = ?, status = ?, evaluated_by = ?, evaluated_at = now() WHERE id = ?")
                .params(requestResubmission ? null : marks, feedback, requestResubmission ? "RESUBMISSION_REQUIRED" : "EVALUATED", Auth.user().userId(), submissionId).update();
        audit.record("SUBMISSION_EVALUATED", "assignment_submission", submissionId, Map.of("marks", String.valueOf(s.get("marks"))),
                Map.of("marks", String.valueOf(marks), "resubmission", requestResubmission));
    }

    @Transactional
    public void publishResults(UUID assignmentId) {
        UUID section = jdbc.sql("SELECT section_id FROM assignment WHERE id = ?").param(assignmentId).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Assignment"));
        access.assertSectionAccess("assignment.manage", section);
        jdbc.sql("UPDATE assignment SET results_published = true, status = 'CLOSED' WHERE id = ?").param(assignmentId).update();
        audit.record("ASSIGNMENT_RESULTS_PUBLISHED", "assignment", assignmentId, null, null);
    }
}
