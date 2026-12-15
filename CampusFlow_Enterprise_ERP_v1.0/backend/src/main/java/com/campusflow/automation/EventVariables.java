package com.campusflow.automation;

import com.campusflow.common.events.DomainEvents.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Maps a domain event to its trigger type and the variables available to conditions and templates. */
@Component
public class EventVariables {
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private final JdbcClient jdbc;

    public EventVariables(JdbcClient jdbc) { this.jdbc = jdbc; }

    public static String money(BigDecimal v) {
        NumberFormat f = NumberFormat.getCurrencyInstance(Locale.of("en", "IN"));
        return f.format(v == null ? BigDecimal.ZERO : v).replace("₹", "₹").replace(".00", "");
    }

    public String triggerType(TenantEvent e) {
        return switch (e) {
            case FeeDueApproaching x -> "FEE_DUE_APPROACHING";
            case FeeOverdue x -> "FEE_OVERDUE";
            case LateFineApplied x -> "LATE_FINE_APPLIED";
            case PaymentSucceeded x -> "PAYMENT_SUCCEEDED";
            case PaymentFailed x -> "PAYMENT_FAILED";
            case StudentMarkedAbsent x -> "STUDENT_ABSENT";
            case ExamApproaching x -> "EXAM_APPROACHING";
            case ResultPublished x -> "RESULT_PUBLISHED";
            case AssignmentDueApproaching x -> "ASSIGNMENT_DUE_APPROACHING";
            case LeaveRequested x -> "LEAVE_REQUESTED";
            case LeaveDecided x -> "LEAVE_DECIDED";
            case EmployeeNotCheckedIn x -> "EMPLOYEE_NOT_CHECKED_IN";
            case PayrollSubmitted x -> "PAYROLL_SUBMITTED";
            case PayrollProcessed x -> "PAYROLL_PROCESSED";
            case AdmissionEnquiryCreated x -> "ADMISSION_ENQUIRY_CREATED";
            case NoticePublished x -> "NOTICE_PUBLISHED";
            default -> "UNKNOWN";
        };
    }

    public Map<String, Object> variables(TenantEvent e) {
        Map<String, Object> v = new HashMap<>();
        v.put("institutionName", jdbc.sql("SELECT name FROM institution WHERE id = ?").param(e.institutionId()).query(String.class).single());
        switch (e) {
            case FeeDueApproaching x -> { student(v, x.studentId()); fee(v, x.studentFeeId()); v.put("amount", money(x.outstanding())); v.put("amountValue", x.outstanding());
                v.put("dueDate", D.format(x.dueDate())); v.put("daysBefore", x.daysBefore()); }
            case FeeOverdue x -> { student(v, x.studentId()); fee(v, x.studentFeeId()); v.put("amount", money(x.outstanding())); v.put("amountValue", x.outstanding());
                v.put("dueDate", D.format(x.dueDate())); v.put("daysOverdue", x.daysOverdue()); }
            case LateFineApplied x -> { student(v, x.studentId()); fee(v, x.studentFeeId()); v.put("fine", money(x.fine())); v.put("date", D.format(x.onDate())); }
            case PaymentSucceeded x -> { student(v, x.studentId()); v.put("amount", money(x.amount())); v.put("receiptNo", x.receiptNo()); }
            case PaymentFailed x -> { student(v, x.studentId()); v.put("reason", x.reason()); }
            case StudentMarkedAbsent x -> { student(v, x.studentId()); v.put("date", D.format(x.date()));
                v.put("period", x.periodNo() == 0 ? "daily register" : String.valueOf(x.periodNo())); v.put("subject", x.subjectName() == null ? "—" : x.subjectName()); }
            case ExamApproaching x -> { v.put("_examId", x.examId()); v.put("examName", x.examName()); v.put("startDate", D.format(x.startDate()));
                v.put("timetable", String.join("; ", jdbc.sql("""
                        SELECT to_char(p.exam_date, 'DD Mon') || ' ' || s.name FROM exam_paper p JOIN subject s ON s.id = p.subject_id
                        WHERE p.exam_id = ? ORDER BY p.exam_date, p.start_time""").param(x.examId()).query(String.class).list())); }
            case ResultPublished x -> { v.put("_examId", x.examId()); v.put("_studentIds", x.studentIds()); v.put("examName", x.examName()); }
            case AssignmentDueApproaching x -> { student(v, x.studentId()); v.put("_assignmentId", x.assignmentId()); v.put("title", x.title());
                v.put("dueAt", DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.ENGLISH).format(x.dueAt().atZone(ZoneId.of("Asia/Kolkata")))); }
            case LeaveRequested x -> { employee(v, x.employeeId()); v.put("_approverEmployeeId", x.approverEmployeeId()); leave(v, x.leaveRequestId()); }
            case LeaveDecided x -> { employee(v, x.employeeId()); leave(v, x.leaveRequestId()); v.put("status", x.status().toLowerCase()); }
            case EmployeeNotCheckedIn x -> { employee(v, x.employeeId()); v.put("date", D.format(x.date()));
                v.put("shiftStart", jdbc.sql("""
                        SELECT to_char(s.start_time, 'HH12:MI AM') FROM employee_shift es JOIN shift s ON s.id = es.shift_id
                        WHERE es.employee_id = ? ORDER BY es.effective_from DESC LIMIT 1""").param(x.employeeId()).query(String.class).optional().orElse("—")); }
            case PayrollSubmitted x -> { v.put("_payrollRunId", x.payrollRunId()); payroll(v, x.payrollRunId()); }
            case PayrollProcessed x -> { v.put("_payrollRunId", x.payrollRunId()); payroll(v, x.payrollRunId()); }
            case AdmissionEnquiryCreated x -> { var r = jdbc.sql("""
                        SELECT e.student_name, e.phone, coalesce(p.name, 'General') AS program FROM admission_enquiry e
                        LEFT JOIN program p ON p.id = e.program_id WHERE e.id = ?""").param(x.enquiryId()).query().singleRow();
                v.put("studentName", r.get("student_name")); v.put("phone", r.get("phone")); v.put("program", r.get("program")); }
            case NoticePublished x -> { v.put("title", x.title()); v.put("_audience", x.audience()); }
            default -> {}
        }
        return v;
    }

    private void student(Map<String, Object> v, UUID studentId) {
        v.put("_studentId", studentId);
        jdbc.sql("""
                SELECT s.first_name || ' ' || s.last_name AS name, cg.name || ' ' || sec.name AS class_name
                FROM student s LEFT JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE'
                LEFT JOIN section sec ON sec.id = en.section_id LEFT JOIN class_group cg ON cg.id = sec.class_group_id WHERE s.id = ?""")
                .param(studentId).query().listOfRows().stream().findFirst().ifPresent(r -> {
                    v.put("studentName", r.get("name"));
                    v.put("className", r.get("class_name") == null ? "" : r.get("class_name"));
                });
    }

    private void fee(Map<String, Object> v, UUID studentFeeId) {
        v.put("feeName", jdbc.sql("SELECT description FROM student_fee WHERE id = ?").param(studentFeeId).query(String.class).optional().orElse("Fee"));
    }

    private void employee(Map<String, Object> v, UUID employeeId) {
        v.put("_employeeId", employeeId);
        v.put("employeeName", jdbc.sql("SELECT first_name || ' ' || last_name FROM employee WHERE id = ?").param(employeeId).query(String.class).optional().orElse(""));
    }

    private void leave(Map<String, Object> v, UUID id) {
        jdbc.sql("""
                SELECT l.from_date, l.to_date, l.days, t.name FROM leave_request l JOIN leave_type t ON t.id = l.leave_type_id WHERE l.id = ?""")
                .param(id).query().listOfRows().stream().findFirst().ifPresent(r -> {
                    v.put("fromDate", D.format(((java.sql.Date) r.get("from_date")).toLocalDate()));
                    v.put("toDate", D.format(((java.sql.Date) r.get("to_date")).toLocalDate()));
                    v.put("days", r.get("days"));
                    v.put("leaveType", r.get("name"));
                });
    }

    private void payroll(Map<String, Object> v, UUID runId) {
        var r = jdbc.sql("SELECT period_year, period_month, employee_count, total_net FROM payroll_run WHERE id = ?").param(runId).query().singleRow();
        v.put("period", LocalDate.of((Integer) r.get("period_year"), (Integer) r.get("period_month"), 1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)));
        v.put("employeeCount", r.get("employee_count"));
        v.put("totalNet", money((BigDecimal) r.get("total_net")));
    }
}
