package com.campusflow.student;

import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.security.CurrentUser;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Record-level (attribute-based) access to student data, shared by every
 * module that exposes student information (attendance, fees, results...).
 * Produces a SQL predicate over alias {@code s} (student) so list queries are
 * filtered in the database, and a single-record assertion for detail calls.
 */
@Component
public class StudentAccess {
    private final JdbcClient jdbc;

    public StudentAccess(JdbcClient jdbc) { this.jdbc = jdbc; }

    public record Filter(String sql, Map<String, Object> params) {
        public JdbcClient.StatementSpec bind(JdbcClient.StatementSpec spec) {
            for (var e : params.entrySet()) spec = spec.param(e.getKey(), e.getValue());
            return spec;
        }
    }

    public Filter filter(String permission) {
        AccessScope scope = Auth.require(permission);
        CurrentUser u = Auth.user();
        return switch (scope) {
            case ALL -> new Filter("TRUE", Map.of());
            case CAMPUS, DEPARTMENT -> u.campusIds().isEmpty() ? new Filter("TRUE", Map.of())
                    : new Filter("s.campus_id = ANY(CAST(:scopeCampuses AS uuid[]))", Map.of("scopeCampuses", com.campusflow.common.util.SqlArrays.uuids(u.campusIds())));
            case ASSIGNED -> {
                if (u.employeeId() == null) yield new Filter("FALSE", Map.of());
                yield new Filter("""
                        EXISTS (SELECT 1 FROM enrolment sen JOIN section ssec ON ssec.id = sen.section_id
                                WHERE sen.student_id = s.id AND sen.status = 'ACTIVE'
                                  AND (ssec.class_teacher_employee_id = :scopeEmp
                                       OR EXISTS (SELECT 1 FROM teaching_assignment sta WHERE sta.section_id = ssec.id AND sta.employee_id = :scopeEmp)))""",
                        Map.of("scopeEmp", u.employeeId()));
            }
            case OWN -> u.studentId() == null ? new Filter("FALSE", Map.of())
                    : new Filter("s.id = :scopeStudent", Map.of("scopeStudent", u.studentId()));
            case CHILDREN -> u.guardianId() == null ? new Filter("FALSE", Map.of())
                    : new Filter("EXISTS (SELECT 1 FROM student_guardian ssg WHERE ssg.student_id = s.id AND ssg.guardian_id = :scopeGuardian)",
                    Map.of("scopeGuardian", u.guardianId()));
        };
    }

    /** Throws 404 (not 403) for records outside the caller's scope so existence is not disclosed. */
    public void assertAccess(String permission, UUID studentId) {
        Filter f = filter(permission);
        var spec = jdbc.sql("SELECT count(*) FROM student s WHERE s.id = :sid AND " + f.sql()).param("sid", studentId);
        Long n = f.bind(spec).query(Long.class).single();
        if (n == 0) throw ApiException.notFound("Student");
    }

    /** Teacher may act on a section only if they teach it or are its class teacher (ALL scope bypasses). */
    public void assertSectionAccess(String permission, UUID sectionId) {
        AccessScope scope = Auth.require(permission);
        if (scope == AccessScope.ALL || scope == AccessScope.CAMPUS || scope == AccessScope.DEPARTMENT) return;
        CurrentUser u = Auth.user();
        if (scope != AccessScope.ASSIGNED || u.employeeId() == null) throw ApiException.forbidden("This class is not assigned to you");
        Long n = jdbc.sql("""
                SELECT count(*) FROM section sec WHERE sec.id = :sec AND (sec.class_teacher_employee_id = :emp
                   OR EXISTS (SELECT 1 FROM teaching_assignment ta WHERE ta.section_id = sec.id AND ta.employee_id = :emp))""")
                .param("sec", sectionId).param("emp", u.employeeId()).query(Long.class).single();
        if (n == 0) throw ApiException.forbidden("This class is not assigned to you");
    }
}
