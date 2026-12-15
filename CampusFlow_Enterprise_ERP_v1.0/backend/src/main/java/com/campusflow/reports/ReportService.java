package com.campusflow.reports;

import com.campusflow.audit.AuditService;
import com.campusflow.common.security.Auth;
import com.campusflow.common.security.CurrentUser;
import com.campusflow.common.web.ApiException;
import com.campusflow.reports.TabularExport.Column;
import com.campusflow.student.StudentAccess;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

/**
 * Report catalogue. Each report declares the permission that guards its
 * data; student-level reports are additionally filtered by the caller's
 * record scope. Exports need reports.export as well and are audited.
 */
@Service
public class ReportService {
    public record Report(String id, String title, String module, String permission, boolean studentScoped, List<Column> columns, String sql) {}

    private static List<Column> cols(String... kv) {
        List<Column> l = new ArrayList<>();
        for (int i = 0; i < kv.length; i += 2) l.add(new Column(kv[i], kv[i + 1]));
        return l;
    }

    static final List<Report> REPORTS = List.of(
            new Report("students", "Student register", "Students", "student.export", true,
                    cols("admissionNo", "Admission no", "name", "Name", "class", "Class", "roll", "Roll", "gender", "Gender", "campus", "Campus",
                            "status", "Status", "hosteller", "Hosteller", "transport", "Transport"), """
                    SELECT s.admission_no AS "admissionNo", s.first_name || ' ' || s.last_name AS name, cg.name || ' ' || sec.name AS class, e.roll_no AS roll,
                           s.gender, c.name AS campus, s.lifecycle_status AS status, CASE WHEN s.is_hosteller THEN 'Yes' ELSE 'No' END AS hosteller,
                           CASE WHEN s.uses_transport THEN 'Yes' ELSE 'No' END AS transport
                    FROM student s JOIN campus c ON c.id = s.campus_id LEFT JOIN enrolment e ON e.student_id = s.id AND e.status = 'ACTIVE'
                    LEFT JOIN section sec ON sec.id = e.section_id LEFT JOIN class_group cg ON cg.id = sec.class_group_id
                    WHERE (CAST(:campus AS uuid) IS NULL OR s.campus_id = :campus) AND {{scope}} ORDER BY cg.sequence, sec.name, e.roll_no"""),
            new Report("attendance-summary", "Student attendance summary", "Attendance", "attendance.read", true,
                    cols("admissionNo", "Admission no", "name", "Name", "class", "Class", "sessions", "Sessions", "present", "Present", "absent", "Absent", "percent", "Attendance %"), """
                    SELECT s.admission_no AS "admissionNo", s.first_name || ' ' || s.last_name AS name, cg.name || ' ' || sec.name AS class,
                           count(r.id) AS sessions, count(r.id) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) AS present,
                           count(r.id) FILTER (WHERE r.status = 'ABSENT') AS absent,
                           round(100.0 * count(r.id) FILTER (WHERE r.status IN ('PRESENT','LATE','EXCUSED')) / NULLIF(count(r.id),0), 1) AS percent
                    FROM student s JOIN enrolment e ON e.student_id = s.id AND e.status = 'ACTIVE' JOIN section sec ON sec.id = e.section_id
                    JOIN class_group cg ON cg.id = sec.class_group_id
                    LEFT JOIN attendance_record r ON r.student_id = s.id AND r.session_id IN (SELECT id FROM attendance_session WHERE session_date BETWEEN :from AND :to)
                    WHERE (CAST(:campus AS uuid) IS NULL OR s.campus_id = :campus) AND {{scope}}
                    GROUP BY s.id, s.admission_no, s.first_name, s.last_name, cg.name, cg.sequence, sec.name ORDER BY cg.sequence, sec.name, name"""),
            new Report("fee-defaulters", "Fee defaulters", "Fees", "fees.read", true,
                    cols("admissionNo", "Admission no", "name", "Name", "class", "Class", "guardianPhone", "Guardian phone", "overdue", "Overdue amount",
                            "oldestDue", "Oldest due date", "daysOverdue", "Days overdue"), """
                    SELECT s.admission_no AS "admissionNo", s.first_name || ' ' || s.last_name AS name, cg.name || ' ' || sec.name AS class,
                           (SELECT g.phone FROM student_guardian sg JOIN guardian g ON g.id = sg.guardian_id WHERE sg.student_id = s.id ORDER BY sg.is_primary DESC LIMIT 1) AS "guardianPhone",
                           sum(sf.amount - sf.concession_amount + sf.fine_amount - sf.fine_waived - sf.paid_amount) AS overdue, min(sf.due_date) AS "oldestDue",
                           CAST(:to AS date) - min(sf.due_date) AS "daysOverdue"
                    FROM student_fee sf JOIN student s ON s.id = sf.student_id LEFT JOIN enrolment e ON e.student_id = s.id AND e.status = 'ACTIVE'
                    LEFT JOIN section sec ON sec.id = e.section_id LEFT JOIN class_group cg ON cg.id = sec.class_group_id
                    WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date < :to AND CAST(:from AS date) IS NOT NULL
                      AND (CAST(:campus AS uuid) IS NULL OR s.campus_id = :campus) AND {{scope}}
                    GROUP BY s.id, s.admission_no, s.first_name, s.last_name, cg.name, sec.name ORDER BY overdue DESC"""),
            new Report("collections", "Fee collections (verified receipts)", "Fees", "fees.read", true,
                    cols("receiptNo", "Receipt no", "date", "Date", "admissionNo", "Admission no", "name", "Student", "method", "Method", "amount", "Amount"), """
                    SELECT r.receipt_no AS "receiptNo", r.issued_at::date AS date, s.admission_no AS "admissionNo", s.first_name || ' ' || s.last_name AS name,
                           r.payment_method AS method, r.amount
                    FROM receipt r JOIN student s ON s.id = r.student_id
                    WHERE r.issued_at::date BETWEEN :from AND :to AND (CAST(:campus AS uuid) IS NULL OR s.campus_id = :campus) AND {{scope}}
                    ORDER BY r.issued_at"""),
            new Report("expenses", "Expense register", "Finance", "finance.read", false,
                    cols("voucherNo", "Voucher", "date", "Date", "category", "Category", "vendor", "Vendor", "description", "Description", "status", "Status", "amount", "Amount"), """
                    SELECT v.voucher_no AS "voucherNo", v.expense_date AS date, c.name AS category, vn.name AS vendor, v.description, v.status, v.amount
                    FROM expense_voucher v JOIN expense_category c ON c.id = v.expense_category_id LEFT JOIN vendor vn ON vn.id = v.vendor_id
                    WHERE v.expense_date BETWEEN :from AND :to ORDER BY v.expense_date"""),
            new Report("staff-attendance", "Staff attendance register", "HR", "staff_attendance.manage", false,
                    cols("code", "Employee code", "name", "Name", "category", "Category", "present", "Present", "late", "Late", "halfDay", "Half day",
                            "leave", "On leave", "lateMinutes", "Late minutes", "overtimeMinutes", "Overtime minutes"), """
                    SELECT e.employee_code AS code, e.first_name || ' ' || e.last_name AS name, e.staff_category AS category,
                           count(*) FILTER (WHERE a.status = 'PRESENT') AS present, count(*) FILTER (WHERE a.status = 'LATE') AS late,
                           count(*) FILTER (WHERE a.status = 'HALF_DAY') AS "halfDay", count(*) FILTER (WHERE a.status = 'ON_LEAVE') AS leave,
                           COALESCE(sum(a.late_minutes),0) AS "lateMinutes", COALESCE(sum(a.overtime_minutes),0) AS "overtimeMinutes"
                    FROM employee e LEFT JOIN staff_attendance a ON a.employee_id = e.id AND a.work_date BETWEEN :from AND :to
                    WHERE e.status = 'ACTIVE' AND (CAST(:campus AS uuid) IS NULL OR e.campus_id = :campus)
                    GROUP BY e.id, e.employee_code, e.first_name, e.last_name, e.staff_category ORDER BY e.employee_code"""),
            new Report("payroll-summary", "Payroll summary (locked runs)", "Payroll", "payroll.read", false,
                    cols("period", "Period", "employees", "Employees", "gross", "Gross", "deductions", "Deductions", "net", "Net pay", "status", "Status"), """
                    SELECT period_year || '-' || lpad(period_month::text, 2, '0') AS period, employee_count AS employees, total_gross AS gross,
                           total_deductions AS deductions, total_net AS net, status
                    FROM payroll_run WHERE status <> 'CANCELLED' AND make_date(period_year, period_month, 1) BETWEEN date_trunc('month', CAST(:from AS date)) AND :to
                      ORDER BY period_year, period_month"""),
            new Report("leave", "Leave register", "HR", "leave.approve", false,
                    cols("name", "Employee", "type", "Leave type", "from", "From", "to", "To", "days", "Days", "status", "Status", "reason", "Reason"), """
                    SELECT e.first_name || ' ' || e.last_name AS name, lt.name AS type, l.from_date AS "from", l.to_date AS "to", l.days, l.status, l.reason
                    FROM leave_request l JOIN employee e ON e.id = l.employee_id JOIN leave_type lt ON lt.id = l.leave_type_id
                    WHERE l.from_date <= :to AND l.to_date >= :from AND (CAST(:campus AS uuid) IS NULL OR e.campus_id = :campus) ORDER BY l.from_date"""),
            new Report("library-overdue", "Library overdue books", "Library", "library.manage", false,
                    cols("title", "Title", "borrower", "Borrower", "issuedOn", "Issued", "dueOn", "Due", "daysOverdue", "Days overdue"), """
                    SELECT b.title, COALESCE(s.first_name || ' ' || s.last_name, e.first_name || ' ' || e.last_name) AS borrower, i.issued_on AS "issuedOn",
                           i.due_on AS "dueOn", CAST(:to AS date) - i.due_on AS "daysOverdue"
                    FROM library_issue i JOIN library_book b ON b.id = i.book_id LEFT JOIN student s ON s.id = i.student_id LEFT JOIN employee e ON e.id = i.employee_id
                    WHERE i.returned_on IS NULL AND i.due_on < :to AND CAST(:from AS date) IS NOT NULL ORDER BY i.due_on"""));

    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final AuditService audit;

    public ReportService(JdbcClient jdbc, StudentAccess access, AuditService audit) {
        this.jdbc = jdbc;
        this.access = access;
        this.audit = audit;
    }

    public List<Map<String, Object>> catalogue() {
        CurrentUser u = Auth.user();
        boolean canExport = u.has("reports.export");
        return REPORTS.stream().filter(r -> u.has(r.permission())).map(r -> Map.<String, Object>of(
                "id", r.id(), "title", r.title(), "module", r.module(), "columns", r.columns(), "exportable", canExport)).toList();
    }

    public record Result(Report report, List<Map<String, Object>> rows) {}

    public Result run(String id, LocalDate from, LocalDate to, UUID campusId) {
        Report r = REPORTS.stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow(() -> ApiException.notFound("Report"));
        Auth.require(r.permission());
        LocalDate t = to != null ? to : LocalDate.now();
        LocalDate f = from != null ? from : t.withDayOfMonth(1);
        if (t.isBefore(f)) throw ApiException.badRequest("'to' is before 'from'");
        String sql = r.sql();
        StudentAccess.Filter filter = r.studentScoped() ? access.filter(r.permission()) : new StudentAccess.Filter("TRUE", Map.of());
        sql = sql.replace("{{scope}}", "(" + filter.sql() + ")");
        var spec = jdbc.sql(sql + " LIMIT 20000").param("from", f).param("to", t).param("campus", campusId);
        return new Result(r, filter.bind(spec).query().listOfRows());
    }

    public byte[] export(String id, String format, LocalDate from, LocalDate to, UUID campusId) {
        Auth.require("reports.export");
        Result res = run(id, from, to, campusId);
        audit.record("REPORT_EXPORTED", "report", null, null, Map.of("report", id, "format", format, "rows", res.rows().size()));
        return "xlsx".equals(format) ? TabularExport.xlsx(res.report().title(), res.report().columns(), res.rows())
                : TabularExport.csv(res.report().columns(), res.rows());
    }
}
