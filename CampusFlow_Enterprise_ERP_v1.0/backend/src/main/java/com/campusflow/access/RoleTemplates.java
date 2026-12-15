package com.campusflow.access;

import com.campusflow.common.security.AccessScope;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.campusflow.common.security.AccessScope.*;

/**
 * Default roles created for every new institution. Administrators can edit
 * the resulting matrix per institution; these are only starting points.
 */
public final class RoleTemplates {
    private RoleTemplates() {}

    public record Template(String code, String name, String portal, String description, Map<String, AccessScope> permissions) {}

    private static final Map<String, AccessScope> EMPLOYEE_SELF = Map.of(
            "staff_attendance.self", OWN, "leave.apply", OWN, "payroll.read", OWN, "notice.read", ALL,
            "employee.read", ALL, "library.read", OWN);

    private static Map<String, AccessScope> with(Map<String, AccessScope> base, Object... pairs) {
        Map<String, AccessScope> m = new LinkedHashMap<>(base);
        for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], (AccessScope) pairs[i + 1]);
        return m;
    }

    public static final List<String> ALL_TENANT_PERMISSIONS = List.of(
            "institution.manage", "users.manage", "access.manage", "audit.read", "dashboard.admin",
            "student.read", "student.create", "student.update", "student.delete", "student.export", "student.sensitive.read",
            "admission.manage", "academic.manage", "academic.read", "syllabus.manage", "material.manage", "assignment.manage",
            "attendance.mark", "attendance.read", "attendance.correct", "exam.manage", "marks.enter", "marks.approve",
            "results.publish", "results.read", "fees.read", "fees.configure", "fees.collect", "fees.waive", "payment.initiate",
            "finance.read", "expense.create", "expense.approve", "budget.manage", "employee.read", "employee.manage",
            "employee.sensitive.read", "staff_attendance.self", "staff_attendance.manage", "leave.apply", "leave.approve",
            "payroll.read", "payroll.prepare", "payroll.approve", "hostel.read", "hostel.manage", "transport.read",
            "transport.manage", "library.read", "library.manage", "operations.manage", "wellbeing.manage",
            "automation.manage", "communication.send", "notice.read", "integrations.manage", "reports.read", "reports.export");

    public static List<Template> all() {
        Map<String, AccessScope> admin = new LinkedHashMap<>();
        ALL_TENANT_PERMISSIONS.forEach(p -> admin.put(p, ALL));
        admin.put("staff_attendance.self", OWN);
        admin.put("leave.apply", OWN);

        return List.of(
            new Template("INSTITUTION_ADMIN", "Institution Administrator", "ADMIN", "Full institutional administration", admin),
            new Template("PRINCIPAL", "Principal / Director", "ADMIN", "Academic and institutional leadership",
                with(EMPLOYEE_SELF, "dashboard.admin", ALL, "student.read", ALL, "student.sensitive.read", ALL, "admission.manage", ALL,
                    "academic.read", ALL, "academic.manage", ALL, "attendance.read", ALL, "attendance.correct", ALL, "exam.manage", ALL,
                    "marks.approve", ALL, "results.publish", ALL, "results.read", ALL, "fees.read", ALL, "finance.read", ALL,
                    "expense.approve", ALL, "leave.approve", ALL, "payroll.read", ALL, "payroll.approve", ALL, "reports.read", ALL,
                    "reports.export", ALL, "communication.send", ALL, "hostel.read", ALL, "transport.read", ALL, "wellbeing.manage", ALL,
                    "audit.read", ALL, "syllabus.manage", ALL)),
            new Template("HOD", "Head of Department", "ADMIN", "Department academics and staff",
                with(EMPLOYEE_SELF, "student.read", CAMPUS, "academic.read", ALL, "attendance.mark", ASSIGNED, "attendance.read", CAMPUS,
                    "syllabus.manage", ASSIGNED, "assignment.manage", ASSIGNED, "material.manage", ASSIGNED, "marks.enter", ASSIGNED,
                    "marks.approve", ALL, "results.read", ALL, "leave.approve", DEPARTMENT, "reports.read", ALL)),
            new Template("TEACHER", "Faculty / Teacher", "TEACHER", "Teaching workspace for assigned classes",
                with(EMPLOYEE_SELF, "student.read", ASSIGNED, "academic.read", ALL, "attendance.mark", ASSIGNED, "attendance.read", ASSIGNED,
                    "attendance.correct", ASSIGNED, "syllabus.manage", ASSIGNED, "material.manage", ASSIGNED, "assignment.manage", ASSIGNED,
                    "marks.enter", ASSIGNED, "results.read", ASSIGNED)),
            new Template("STAFF", "Non-teaching Staff", "STAFF", "Self-service for support staff", new LinkedHashMap<>(EMPLOYEE_SELF)),
            new Template("DRIVER", "Driver / Conductor", "STAFF", "Transport duty and self-service",
                with(EMPLOYEE_SELF, "transport.read", OWN)),
            new Template("ACCOUNTANT", "Accountant / Finance Officer", "FINANCE", "Fees, collections and expenses",
                with(EMPLOYEE_SELF, "student.read", ALL, "fees.read", ALL, "fees.collect", ALL, "fees.configure", ALL, "finance.read", ALL,
                    "expense.create", ALL, "budget.manage", ALL, "reports.read", ALL, "reports.export", ALL, "payroll.read", ALL)),
            new Template("HR_MANAGER", "HR Manager", "HR", "Workforce, leave and payroll preparation",
                with(EMPLOYEE_SELF, "employee.manage", ALL, "employee.sensitive.read", ALL, "staff_attendance.manage", ALL,
                    "leave.approve", ALL, "payroll.prepare", ALL, "payroll.read", ALL, "reports.read", ALL)),
            new Template("LIBRARIAN", "Librarian", "ADMIN", "Library catalogue and circulation",
                with(EMPLOYEE_SELF, "library.manage", ALL, "library.read", ALL, "student.read", CAMPUS)),
            new Template("TRANSPORT_MANAGER", "Transport Manager", "ADMIN", "Fleet, routes and allocations",
                with(EMPLOYEE_SELF, "transport.manage", ALL, "transport.read", ALL, "student.read", CAMPUS)),
            new Template("HOSTEL_WARDEN", "Hostel Warden", "ADMIN", "Rooms, allocations and hostel attendance",
                with(EMPLOYEE_SELF, "hostel.manage", ALL, "hostel.read", ALL, "student.read", CAMPUS)),
            new Template("EXAM_CONTROLLER", "Examination Controller", "ADMIN", "Examinations, marks approval and results",
                with(EMPLOYEE_SELF, "exam.manage", ALL, "marks.approve", ALL, "results.publish", ALL, "results.read", ALL,
                    "student.read", ALL, "academic.read", ALL)),
            new Template("ADMISSION_COUNSELLOR", "Admission Counsellor", "ADMIN", "Enquiries and admissions",
                with(EMPLOYEE_SELF, "admission.manage", ALL, "student.create", ALL, "student.read", CAMPUS)),
            new Template("STUDENT", "Student", "STUDENT", "Student self-service portal",
                Map.ofEntries(Map.entry("student.read", OWN), Map.entry("attendance.read", OWN), Map.entry("academic.read", OWN),
                    Map.entry("assignment.submit", OWN), Map.entry("results.read", OWN), Map.entry("fees.read", OWN),
                    Map.entry("payment.initiate", OWN), Map.entry("hostel.read", OWN), Map.entry("transport.read", OWN),
                    Map.entry("library.read", OWN), Map.entry("notice.read", ALL))),
            new Template("PARENT", "Parent / Guardian", "PARENT", "Family portal for linked children",
                Map.ofEntries(Map.entry("student.read", CHILDREN), Map.entry("attendance.read", CHILDREN), Map.entry("academic.read", CHILDREN),
                    Map.entry("results.read", CHILDREN), Map.entry("fees.read", CHILDREN), Map.entry("payment.initiate", CHILDREN),
                    Map.entry("hostel.read", CHILDREN), Map.entry("transport.read", CHILDREN), Map.entry("notice.read", ALL)))
        );
    }
}
