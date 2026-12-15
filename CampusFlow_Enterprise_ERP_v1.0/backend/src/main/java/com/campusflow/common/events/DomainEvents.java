package com.campusflow.common.events;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Domain events published inside business transactions and consumed after
 * commit (automation engine, notifications). Kept as plain records so they
 * can later be serialised onto a message broker unchanged.
 */
public final class DomainEvents {
    private DomainEvents() {}

    public interface TenantEvent { UUID institutionId(); String eventKey(); }

    public record StudentMarkedAbsent(UUID institutionId, UUID sessionId, UUID studentId, UUID sectionId,
                                      LocalDate date, int periodNo, String subjectName) implements TenantEvent {
        public String eventKey() { return "absent:" + sessionId + ":" + studentId; }
    }

    public record PaymentSucceeded(UUID institutionId, UUID paymentOrderId, UUID studentId, UUID receiptId,
                                   String receiptNo, BigDecimal amount) implements TenantEvent {
        public String eventKey() { return "payment-ok:" + paymentOrderId; }
    }

    public record PaymentFailed(UUID institutionId, UUID paymentOrderId, UUID studentId, String reason) implements TenantEvent {
        public String eventKey() { return "payment-failed:" + paymentOrderId; }
    }

    public record LateFineApplied(UUID institutionId, UUID studentFeeId, UUID studentId, BigDecimal fine,
                                  LocalDate onDate) implements TenantEvent {
        public String eventKey() { return "fine:" + studentFeeId + ":" + onDate; }
    }

    public record FeeDueApproaching(UUID institutionId, UUID studentFeeId, UUID studentId, LocalDate dueDate,
                                    BigDecimal outstanding, int daysBefore) implements TenantEvent {
        public String eventKey() { return "fee-due:" + studentFeeId + ":" + daysBefore; }
    }

    public record FeeOverdue(UUID institutionId, UUID studentFeeId, UUID studentId, LocalDate dueDate,
                             BigDecimal outstanding, int daysOverdue) implements TenantEvent {
        public String eventKey() { return "fee-overdue:" + studentFeeId + ":" + daysOverdue; }
    }

    public record ResultPublished(UUID institutionId, UUID examId, String examName, List<UUID> studentIds) implements TenantEvent {
        public String eventKey() { return "result:" + examId; }
    }

    public record AssignmentDueApproaching(UUID institutionId, UUID assignmentId, UUID studentId, String title,
                                           java.time.Instant dueAt) implements TenantEvent {
        public String eventKey() { return "assignment-due:" + assignmentId + ":" + studentId; }
    }

    public record ExamApproaching(UUID institutionId, UUID examId, String examName, LocalDate startDate) implements TenantEvent {
        public String eventKey() { return "exam-near:" + examId; }
    }

    public record LeaveRequested(UUID institutionId, UUID leaveRequestId, UUID employeeId, UUID approverEmployeeId) implements TenantEvent {
        public String eventKey() { return "leave-req:" + leaveRequestId; }
    }

    public record LeaveDecided(UUID institutionId, UUID leaveRequestId, UUID employeeId, String status) implements TenantEvent {
        public String eventKey() { return "leave-decided:" + leaveRequestId; }
    }

    public record EmployeeNotCheckedIn(UUID institutionId, UUID employeeId, LocalDate date) implements TenantEvent {
        public String eventKey() { return "no-checkin:" + employeeId + ":" + date; }
    }

    public record PayrollSubmitted(UUID institutionId, UUID payrollRunId, int year, int month) implements TenantEvent {
        public String eventKey() { return "payroll-submitted:" + payrollRunId; }
    }

    public record PayrollProcessed(UUID institutionId, UUID payrollRunId, int year, int month) implements TenantEvent {
        public String eventKey() { return "payroll-processed:" + payrollRunId; }
    }

    public record AdmissionEnquiryCreated(UUID institutionId, UUID enquiryId, String studentName) implements TenantEvent {
        public String eventKey() { return "enquiry:" + enquiryId; }
    }

    public record NoticePublished(UUID institutionId, UUID noticeId, String title, String audience) implements TenantEvent {
        public String eventKey() { return "notice:" + noticeId; }
    }
}
