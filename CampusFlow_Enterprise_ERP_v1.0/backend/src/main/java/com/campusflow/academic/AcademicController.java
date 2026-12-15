package com.campusflow.academic;

import com.campusflow.audit.AuditService;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Programmes, classes, sections, subjects, teaching assignments and timetable. */
@RestController
@RequestMapping("/api/v1/academic")
public class AcademicController {
    private final JdbcClient jdbc;
    private final AuditService audit;

    public AcademicController(JdbcClient jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @GetMapping("/structure")
    public Map<String, Object> structure() {
        Auth.user();
        return Map.of(
                "programs", jdbc.sql("SELECT id, code, name, level FROM program ORDER BY name").query().listOfRows(),
                "classGroups", jdbc.sql("SELECT cg.id, cg.name, cg.program_id AS \"programId\", p.name AS \"program\" FROM class_group cg JOIN program p ON p.id = cg.program_id ORDER BY p.name, cg.sequence").query().listOfRows(),
                "subjects", jdbc.sql("SELECT id, code, name, subject_type AS \"type\" FROM subject ORDER BY name").query().listOfRows(),
                "sections", sections(null));
    }

    @GetMapping("/sections")
    public List<Map<String, Object>> sections(@RequestParam(required = false) Boolean mine) {
        var u = Auth.user();
        boolean onlyMine = Boolean.TRUE.equals(mine) || (u.scope("attendance.mark") == AccessScope.ASSIGNED && !u.has("academic.manage"));
        return jdbc.sql("""
                SELECT sec.id, sec.name, cg.name AS "className", cg.id AS "classGroupId", sec.capacity, sec.room, c.name AS "campus", sec.campus_id AS "campusId",
                       ay.name AS "academicYear", (SELECT e.first_name || ' ' || e.last_name FROM employee e WHERE e.id = sec.class_teacher_employee_id) AS "classTeacher",
                       (SELECT count(*) FROM enrolment en WHERE en.section_id = sec.id AND en.status = 'ACTIVE') AS "enrolled"
                FROM section sec JOIN class_group cg ON cg.id = sec.class_group_id JOIN campus c ON c.id = sec.campus_id
                JOIN academic_year ay ON ay.id = sec.academic_year_id AND ay.is_current
                WHERE (NOT :mine OR sec.class_teacher_employee_id = :emp OR EXISTS (SELECT 1 FROM teaching_assignment ta WHERE ta.section_id = sec.id AND ta.employee_id = :emp))
                ORDER BY cg.name, sec.name""")
                .param("mine", onlyMine).param("emp", u.employeeId()).query().listOfRows();
    }

    /** Teacher's own subjects per section (for attendance, assignments, marks). */
    @GetMapping("/my-teaching")
    public List<Map<String, Object>> myTeaching() {
        var u = Auth.user();
        if (u.employeeId() == null) return List.of();
        return jdbc.sql("""
                SELECT ta.id, sec.id AS "sectionId", cg.name || ' ' || sec.name AS "section", sub.id AS "subjectId", sub.name AS "subject",
                       (SELECT count(*) FROM enrolment en WHERE en.section_id = sec.id AND en.status = 'ACTIVE') AS "students",
                       sec.class_teacher_employee_id = ta.employee_id AS "isClassTeacher"
                FROM teaching_assignment ta JOIN section sec ON sec.id = ta.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                JOIN subject sub ON sub.id = ta.subject_id WHERE ta.employee_id = ? ORDER BY cg.name, sec.name, sub.name""")
                .param(u.employeeId()).query().listOfRows();
    }

    @GetMapping("/timetable")
    public List<Map<String, Object>> timetable(@RequestParam(required = false) UUID sectionId, @RequestParam(required = false) UUID employeeId) {
        var u = Auth.user();
        UUID sec = sectionId;
        UUID emp = employeeId;
        if (sec == null && emp == null) {
            if (u.employeeId() != null) emp = u.employeeId();
            else if (u.studentId() != null) sec = currentSection(u.studentId());
        }
        if (sec == null && emp == null) throw ApiException.badRequest("Choose a section or teacher");
        return jdbc.sql("""
                SELECT t.id, t.day_of_week AS "day", t.period_no AS "period", to_char(t.start_time, 'HH24:MI') AS "start", to_char(t.end_time, 'HH24:MI') AS "end",
                       t.room, sub.name AS "subject", sub.id AS "subjectId", e.first_name || ' ' || e.last_name AS "teacher", cg.name || ' ' || s.name AS "section",
                       s.id AS "sectionId"
                FROM timetable_slot t JOIN subject sub ON sub.id = t.subject_id JOIN employee e ON e.id = t.employee_id
                JOIN section s ON s.id = t.section_id JOIN class_group cg ON cg.id = s.class_group_id
                WHERE (CAST(:sec AS uuid) IS NULL OR t.section_id = :sec) AND (CAST(:emp AS uuid) IS NULL OR t.employee_id = :emp)
                ORDER BY t.day_of_week, t.period_no""").param("sec", sec).param("emp", emp).query().listOfRows();
    }

    private UUID currentSection(UUID studentId) {
        return jdbc.sql("SELECT section_id FROM enrolment WHERE student_id = ? AND status = 'ACTIVE'").param(studentId).query(UUID.class).optional().orElse(null);
    }

    public record SlotInput(@NotNull UUID sectionId, @NotNull UUID subjectId, @NotNull UUID employeeId, int dayOfWeek, int periodNo,
                            @NotNull LocalTime start, @NotNull LocalTime end, String room) {}

    /** Creates a timetable slot after checking teacher and room conflicts. */
    @PostMapping("/timetable")
    @Transactional
    public Map<String, Object> addSlot(@Valid @RequestBody SlotInput in) {
        Auth.require("academic.manage");
        Long clash = jdbc.sql("""
                SELECT count(*) FROM timetable_slot WHERE day_of_week = ? AND start_time < ? AND end_time > ?
                AND (employee_id = ? OR section_id = ? OR (room IS NOT NULL AND room = ?))""")
                .params(in.dayOfWeek(), in.end(), in.start(), in.employeeId(), in.sectionId(), in.room()).query(Long.class).single();
        if (clash > 0) throw ApiException.conflict("The teacher, section or room is already booked in that period");
        UUID inst = TenantContext.requireInstitutionId();
        UUID id = jdbc.sql("""
                INSERT INTO timetable_slot (institution_id, section_id, subject_id, employee_id, day_of_week, period_no, start_time, end_time, room)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, in.sectionId(), in.subjectId(), in.employeeId(), in.dayOfWeek(), in.periodNo(), in.start(), in.end(), in.room()).query(UUID.class).single();
        jdbc.sql("INSERT INTO teaching_assignment (institution_id, employee_id, section_id, subject_id) VALUES (?,?,?,?) ON CONFLICT DO NOTHING")
                .params(inst, in.employeeId(), in.sectionId(), in.subjectId()).update();
        audit.record("TIMETABLE_SLOT_CREATED", "timetable_slot", id, null, in);
        return Map.of("id", id);
    }

    public record SectionInput(@NotNull UUID classGroupId, @NotNull UUID campusId, @NotBlank String name, int capacity, String room, UUID classTeacherEmployeeId) {}

    @PostMapping("/sections")
    @Transactional
    public Map<String, Object> addSection(@Valid @RequestBody SectionInput in) {
        Auth.require("academic.manage");
        UUID inst = TenantContext.requireInstitutionId();
        UUID year = jdbc.sql("SELECT id FROM academic_year WHERE is_current").query(UUID.class).single();
        UUID id = jdbc.sql("""
                INSERT INTO section (institution_id, campus_id, class_group_id, academic_year_id, name, capacity, room, class_teacher_employee_id)
                VALUES (?,?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, in.campusId(), in.classGroupId(), year, in.name(), in.capacity(), in.room(), in.classTeacherEmployeeId()).query(UUID.class).single();
        audit.record("SECTION_CREATED", "section", id, null, in);
        return Map.of("id", id);
    }

    @PostMapping("/teaching-assignments")
    @Transactional
    public Map<String, Object> assign(@RequestBody Map<String, UUID> body) {
        Auth.require("academic.manage");
        jdbc.sql("INSERT INTO teaching_assignment (institution_id, employee_id, section_id, subject_id) VALUES (?,?,?,?) ON CONFLICT DO NOTHING")
                .params(TenantContext.requireInstitutionId(), body.get("employeeId"), body.get("sectionId"), body.get("subjectId")).update();
        audit.record("TEACHING_ASSIGNED", "teaching_assignment", body.get("employeeId"), null, body);
        return Map.of("ok", true);
    }
}
