package com.campusflow.automation;

import java.util.List;
import java.util.Map;

/** Built-in triggers, starter workflows (all disabled until the institution enables them) and message templates. */
public final class WorkflowCatalogue {
    private WorkflowCatalogue() {}

    public record WorkflowDef(String code, String name, String description, String triggerType,
                              Map<String, Object> triggerConfig, List<Map<String, Object>> conditions, List<Map<String, Object>> actions) {}

    public record TriggerInfo(String type, String label, String subject, List<String> variables, List<String> audiences) {}

    public static final List<TriggerInfo> TRIGGERS = List.of(
        new TriggerInfo("FEE_DUE_APPROACHING", "Fee due date approaching", "STUDENT", List.of("studentName", "amount", "dueDate", "feeName", "daysBefore"), List.of("PARENTS", "STUDENT", "FINANCE_STAFF")),
        new TriggerInfo("FEE_OVERDUE", "Fee overdue", "STUDENT", List.of("studentName", "amount", "dueDate", "feeName", "daysOverdue"), List.of("PARENTS", "STUDENT", "FINANCE_STAFF")),
        new TriggerInfo("LATE_FINE_APPLIED", "Late fine applied", "STUDENT", List.of("studentName", "fine", "feeName", "date"), List.of("PARENTS", "STUDENT")),
        new TriggerInfo("PAYMENT_SUCCEEDED", "Payment successful", "STUDENT", List.of("studentName", "amount", "receiptNo"), List.of("PARENTS", "STUDENT", "FINANCE_STAFF")),
        new TriggerInfo("PAYMENT_FAILED", "Payment failed", "STUDENT", List.of("studentName", "reason"), List.of("PARENTS", "STUDENT")),
        new TriggerInfo("STUDENT_ABSENT", "Student marked absent", "STUDENT", List.of("studentName", "className", "date", "period", "subject"), List.of("PARENTS", "CLASS_TEACHER")),
        new TriggerInfo("ATTENDANCE_BELOW_THRESHOLD", "Attendance below threshold", "STUDENT", List.of("studentName", "percentage", "threshold"), List.of("PARENTS", "CLASS_TEACHER")),
        new TriggerInfo("EXAM_APPROACHING", "Examination approaching", "EXAM", List.of("examName", "startDate", "timetable"), List.of("STUDENTS_OF_EXAM", "PARENTS_OF_EXAM", "TEACHERS_OF_EXAM")),
        new TriggerInfo("RESULT_PUBLISHED", "Examination result published", "EXAM", List.of("examName", "studentName"), List.of("PARENTS", "STUDENT")),
        new TriggerInfo("ASSIGNMENT_DUE_APPROACHING", "Assignment deadline approaching (not submitted)", "STUDENT", List.of("studentName", "title", "dueAt"), List.of("STUDENT", "PARENTS", "SUBJECT_TEACHER")),
        new TriggerInfo("LEAVE_REQUESTED", "Leave request submitted", "EMPLOYEE", List.of("employeeName", "fromDate", "toDate", "days", "leaveType"), List.of("APPROVER", "HR_STAFF")),
        new TriggerInfo("LEAVE_DECIDED", "Leave request approved / rejected", "EMPLOYEE", List.of("employeeName", "status", "fromDate", "toDate"), List.of("EMPLOYEE")),
        new TriggerInfo("EMPLOYEE_NOT_CHECKED_IN", "Employee not checked in", "EMPLOYEE", List.of("employeeName", "date", "shiftStart"), List.of("EMPLOYEE", "SUPERVISOR")),
        new TriggerInfo("PAYROLL_SUBMITTED", "Payroll submitted for approval", "PAYROLL", List.of("period", "employeeCount", "totalNet"), List.of("PAYROLL_APPROVERS", "HR_STAFF", "FINANCE_STAFF")),
        new TriggerInfo("PAYROLL_PROCESSED", "Payroll processed", "PAYROLL", List.of("period"), List.of("ALL_EMPLOYEES_IN_RUN", "HR_STAFF")),
        new TriggerInfo("ADMISSION_ENQUIRY_CREATED", "New admission enquiry", "ENQUIRY", List.of("studentName", "phone", "program"), List.of("ADMISSION_TEAM")),
        new TriggerInfo("NOTICE_PUBLISHED", "New notice published", "NOTICE", List.of("title"), List.of("NOTICE_AUDIENCE")));

    private static Map<String, Object> notify(String audience, List<String> channels, String template) {
        return Map.of("type", "NOTIFY", "audience", audience, "channels", channels, "template", template);
    }

    public static List<WorkflowDef> defaults() {
        return List.of(
            new WorkflowDef("FEE_REMINDER", "A · Pending fee reminder", "Reminds families before a due date and escalates overdue balances to finance.",
                "FEE_DUE_APPROACHING", Map.of("daysBefore", List.of(7, 3, 1)),
                List.of(Map.of("field", "amount", "op", "gt", "value", 0)),
                List.of(notify("PARENTS", List.of("EMAIL", "WHATSAPP", "IN_APP"), "FEE_DUE"), notify("STUDENT", List.of("IN_APP"), "FEE_DUE"))),
            new WorkflowDef("FEE_OVERDUE_ESCALATION", "A · Overdue fee escalation", "Escalates balances overdue by 15 days or more to finance staff.",
                "FEE_OVERDUE", Map.of("daysOverdue", List.of(1, 7, 15, 30)),
                List.of(Map.of("field", "daysOverdue", "op", "gte", "value", 15)),
                List.of(notify("FINANCE_STAFF", List.of("IN_APP", "EMAIL"), "FEE_ESCALATION"), notify("PARENTS", List.of("EMAIL", "SMS"), "FEE_OVERDUE"))),
            new WorkflowDef("LATE_FINE_NOTICE", "B · Late fine notification", "Informs families when the configured late fine is posted to the ledger.",
                "LATE_FINE_APPLIED", Map.of(), List.of(),
                List.of(notify("PARENTS", List.of("EMAIL", "IN_APP"), "LATE_FINE"), notify("STUDENT", List.of("IN_APP"), "LATE_FINE"))),
            new WorkflowDef("ABSENCE_ALERT", "C · Student absence alert", "Alerts guardians and the class teacher when a student is marked absent.",
                "STUDENT_ABSENT", Map.of(), List.of(),
                List.of(notify("PARENTS", List.of("SMS", "WHATSAPP", "IN_APP"), "ABSENT"), notify("CLASS_TEACHER", List.of("IN_APP"), "ABSENT_TEACHER"))),
            new WorkflowDef("EXAM_REMINDER", "D · Upcoming examination", "Shares the examination timetable with students, parents and teachers.",
                "EXAM_APPROACHING", Map.of("daysBefore", 3), List.of(),
                List.of(notify("STUDENTS_OF_EXAM", List.of("IN_APP", "EMAIL"), "EXAM_SOON"), notify("PARENTS_OF_EXAM", List.of("EMAIL"), "EXAM_SOON"),
                        notify("TEACHERS_OF_EXAM", List.of("IN_APP"), "EXAM_SOON"))),
            new WorkflowDef("ASSIGNMENT_DEADLINE", "E · Assignment deadline", "Reminds students without a valid submission 24 hours before the deadline.",
                "ASSIGNMENT_DUE_APPROACHING", Map.of("hoursBefore", 24), List.of(),
                List.of(notify("STUDENT", List.of("IN_APP", "EMAIL"), "ASSIGNMENT_DUE"), notify("PARENTS", List.of("IN_APP"), "ASSIGNMENT_DUE"))),
            new WorkflowDef("STAFF_NO_CHECKIN", "F · Staff not checked in", "Notifies the employee and supervisor when no check-in is recorded after shift start and grace.",
                "EMPLOYEE_NOT_CHECKED_IN", Map.of("minutesAfterShiftStart", 30), List.of(),
                List.of(notify("EMPLOYEE", List.of("IN_APP", "SMS"), "NO_CHECKIN"), notify("SUPERVISOR", List.of("IN_APP"), "NO_CHECKIN_SUPERVISOR"))),
            new WorkflowDef("PAYROLL_APPROVAL", "G · Payroll approval task", "Creates an approval task for authorised staff when HR submits payroll. Payroll is processed only after approval.",
                "PAYROLL_SUBMITTED", Map.of(), List.of(),
                List.of(notify("PAYROLL_APPROVERS", List.of("IN_APP", "EMAIL"), "PAYROLL_APPROVAL"), notify("FINANCE_STAFF", List.of("IN_APP"), "PAYROLL_APPROVAL"))),
            new WorkflowDef("PAYSLIP_READY", "G · Payslips published", "Informs employees when an approved payroll run is locked and payslips are available.",
                "PAYROLL_PROCESSED", Map.of(), List.of(), List.of(notify("ALL_EMPLOYEES_IN_RUN", List.of("IN_APP"), "PAYSLIP_READY"))),
            new WorkflowDef("PAYMENT_CONFIRMATION", "Payment confirmation", "Sends the receipt number to the family after a verified payment.",
                "PAYMENT_SUCCEEDED", Map.of(), List.of(),
                List.of(notify("PARENTS", List.of("EMAIL", "IN_APP"), "PAYMENT_OK"), notify("STUDENT", List.of("IN_APP"), "PAYMENT_OK"))),
            new WorkflowDef("RESULT_ANNOUNCEMENT", "Result publication", "Announces published results to students and parents.",
                "RESULT_PUBLISHED", Map.of(), List.of(), List.of(notify("PARENTS", List.of("IN_APP", "EMAIL"), "RESULT"), notify("STUDENT", List.of("IN_APP"), "RESULT"))),
            new WorkflowDef("LEAVE_ROUTING", "Leave request routing", "Routes leave requests to the reporting manager.",
                "LEAVE_REQUESTED", Map.of(), List.of(), List.of(notify("APPROVER", List.of("IN_APP", "EMAIL"), "LEAVE_REQUEST"))),
            new WorkflowDef("LEAVE_OUTCOME", "Leave decision", "Tells the employee the leave decision.",
                "LEAVE_DECIDED", Map.of(), List.of(), List.of(notify("EMPLOYEE", List.of("IN_APP"), "LEAVE_DECIDED"))),
            new WorkflowDef("ENQUIRY_ASSIGNMENT", "New admission enquiry", "Alerts the admissions team to new enquiries.",
                "ADMISSION_ENQUIRY_CREATED", Map.of(), List.of(), List.of(notify("ADMISSION_TEAM", List.of("IN_APP"), "ENQUIRY"))),
            new WorkflowDef("NOTICE_BROADCAST", "Notice broadcast", "Delivers new notices to the selected audience in-app.",
                "NOTICE_PUBLISHED", Map.of(), List.of(), List.of(notify("NOTICE_AUDIENCE", List.of("IN_APP"), "NOTICE"))));
    }

    /** {code, name, channel, subject, body}. Bodies use {{variable}} placeholders. */
    public static List<String[]> templates() {
        String any = "ANY";
        return List.of(
            new String[]{"FEE_DUE", "Fee due reminder", any, "Fee due on {{dueDate}} for {{studentName}}", "Dear Parent, {{feeName}} of {{amount}} for {{studentName}} is due on {{dueDate}}. Pay securely from the CampusFlow parent portal. – {{institutionName}}"},
            new String[]{"FEE_OVERDUE", "Fee overdue", any, "Overdue fee for {{studentName}}", "Dear Parent, {{feeName}} of {{amount}} for {{studentName}} was due on {{dueDate}} and is now {{daysOverdue}} days overdue. Late fines apply as per institution policy. – {{institutionName}}"},
            new String[]{"FEE_ESCALATION", "Overdue escalation (finance)", any, "Escalation: {{studentName}} overdue {{daysOverdue}} days", "{{studentName}} ({{className}}) has {{amount}} outstanding on {{feeName}}, {{daysOverdue}} days past due. Please follow up with the family."},
            new String[]{"LATE_FINE", "Late fine applied", any, "Late fine applied for {{studentName}}", "A late fine of {{fine}} has been added to {{feeName}} for {{studentName}} on {{date}}. – {{institutionName}}"},
            new String[]{"ABSENT", "Absence alert", any, "{{studentName}} marked absent", "Dear Parent, {{studentName}} ({{className}}) was marked absent on {{date}}, period {{period}} ({{subject}}). Please contact the class teacher if this is unexpected. – {{institutionName}}"},
            new String[]{"ABSENT_TEACHER", "Absence alert (class teacher)", any, "Absent: {{studentName}}", "{{studentName}} was marked absent in {{className}} on {{date}}, period {{period}}."},
            new String[]{"EXAM_SOON", "Examination reminder", any, "{{examName}} begins {{startDate}}", "{{examName}} begins on {{startDate}}. Timetable: {{timetable}}. – {{institutionName}}"},
            new String[]{"ASSIGNMENT_DUE", "Assignment deadline", any, "Assignment due: {{title}}", "The assignment \"{{title}}\" for {{studentName}} is due at {{dueAt}} and has not been submitted yet."},
            new String[]{"NO_CHECKIN", "Missing check-in", any, "No check-in recorded today", "Dear {{employeeName}}, no check-in has been recorded for {{date}} (shift starts {{shiftStart}}). If you are on duty, please check in or request a correction."},
            new String[]{"NO_CHECKIN_SUPERVISOR", "Missing check-in (supervisor)", any, "{{employeeName}} has not checked in", "{{employeeName}} has not checked in on {{date}}. Shift start: {{shiftStart}}."},
            new String[]{"PAYROLL_APPROVAL", "Payroll approval task", any, "Payroll {{period}} awaiting approval", "Payroll for {{period}} ({{employeeCount}} employees, net {{totalNet}}) has been submitted and needs authorised approval in CampusFlow."},
            new String[]{"PAYSLIP_READY", "Payslip available", any, "Your payslip for {{period}} is ready", "Your payslip for {{period}} is now available in CampusFlow."},
            new String[]{"PAYMENT_OK", "Payment receipt", any, "Payment received – receipt {{receiptNo}}", "We have received {{amount}} for {{studentName}}. Receipt {{receiptNo}} is available in the portal. Thank you. – {{institutionName}}"},
            new String[]{"RESULT", "Result published", any, "{{examName}} results published", "Results for {{examName}} are now available for {{studentName}} in CampusFlow."},
            new String[]{"LEAVE_REQUEST", "Leave approval request", any, "Leave request from {{employeeName}}", "{{employeeName}} has requested {{leaveType}} from {{fromDate}} to {{toDate}} ({{days}} days)."},
            new String[]{"LEAVE_DECIDED", "Leave decision", any, "Leave {{status}}", "Your leave from {{fromDate}} to {{toDate}} has been {{status}}."},
            new String[]{"ENQUIRY", "New enquiry", any, "New enquiry: {{studentName}}", "New admission enquiry for {{studentName}} ({{program}}). Contact: {{phone}}."},
            new String[]{"NOTICE", "Notice", any, "{{title}}", "A new notice has been published: {{title}}."});
    }
}
