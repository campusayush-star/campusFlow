package com.campusflow.hrms;

import com.campusflow.audit.AuditService;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class LeaveService {
    private final JdbcClient jdbc;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final StaffAttendanceService attendance;

    public LeaveService(JdbcClient jdbc, AuditService audit, ApplicationEventPublisher events, StaffAttendanceService attendance) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.events = events;
        this.attendance = attendance;
    }

    public record LeaveInput(UUID leaveTypeId, LocalDate fromDate, LocalDate toDate, boolean halfDay, String reason) {}

    /** Working days in the range: excludes the employee's weekly offs and institution holidays. */
    public BigDecimal countDays(UUID employeeId, LocalDate from, LocalDate to, boolean halfDay) {
        Set<LocalDate> holidays = new HashSet<>(jdbc.sql("SELECT holiday_date FROM holiday WHERE holiday_date BETWEEN ? AND ?").params(from, to)
                .query(java.sql.Date.class).list().stream().map(java.sql.Date::toLocalDate).toList());
        String offs = attendance.shiftFor(employeeId, from).weeklyOffs();
        int n = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (offs.contains(d.getDayOfWeek().name().substring(0, 3)) || holidays.contains(d)) continue;
            n++;
        }
        if (halfDay) {
            if (!from.equals(to)) throw ApiException.badRequest("Half-day leave must be a single date");
            return n == 0 ? BigDecimal.ZERO : new BigDecimal("0.5");
        }
        return BigDecimal.valueOf(n);
    }

    @Transactional
    public Map<String, Object> apply(LeaveInput in) {
        Auth.require("leave.apply");
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        if (in.fromDate() == null || in.toDate() == null || in.toDate().isBefore(in.fromDate())) throw ApiException.badRequest("Check the leave dates");
        if (in.reason() == null || in.reason().isBlank()) throw ApiException.badRequest("Give a reason");
        BigDecimal days = countDays(emp, in.fromDate(), in.toDate(), in.halfDay());
        if (days.signum() == 0) throw ApiException.badRequest("The selected dates are holidays or weekly offs");
        Long overlap = jdbc.sql("SELECT count(*) FROM leave_request WHERE employee_id = ? AND status IN ('PENDING','APPROVED') AND from_date <= ? AND to_date >= ?")
                .params(emp, in.toDate(), in.fromDate()).query(Long.class).single();
        if (overlap > 0) throw ApiException.conflict("You already have leave applied for some of these dates");
        var type = jdbc.sql("SELECT code, paid FROM leave_type WHERE id = ?").param(in.leaveTypeId()).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("Unknown leave type"));
        if (Boolean.TRUE.equals(type.get("paid"))) {
            BigDecimal available = jdbc.sql("SELECT coalesce(allocated - used, 0) FROM leave_balance WHERE employee_id = ? AND leave_type_id = ? AND year = ?")
                    .params(emp, in.leaveTypeId(), in.fromDate().getYear()).query(BigDecimal.class).optional().orElse(BigDecimal.ZERO);
            BigDecimal pending = jdbc.sql("SELECT coalesce(sum(days), 0) FROM leave_request WHERE employee_id = ? AND leave_type_id = ? AND status = 'PENDING'")
                    .params(emp, in.leaveTypeId()).query(BigDecimal.class).single();
            if (available.subtract(pending).compareTo(days) < 0) {
                throw ApiException.unprocessable("INSUFFICIENT_BALANCE", "Only " + available.subtract(pending) + " day(s) available. Choose leave without pay for the rest.");
            }
        }
        UUID approver = jdbc.sql("SELECT reporting_manager_id FROM employee WHERE id = ?").param(emp).query(UUID.class).optional().orElse(null);
        UUID id = jdbc.sql("""
                INSERT INTO leave_request (institution_id, employee_id, leave_type_id, from_date, to_date, days, half_day, reason, approver_employee_id)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id""")
                .params(TenantContext.requireInstitutionId(), emp, in.leaveTypeId(), in.fromDate(), in.toDate(), days, in.halfDay(), in.reason(), approver)
                .query(UUID.class).single();
        audit.record("LEAVE_REQUESTED", "leave_request", id, null, Map.of("days", days, "from", in.fromDate().toString()));
        events.publishEvent(new DomainEvents.LeaveRequested(TenantContext.requireInstitutionId(), id, emp, approver));
        return Map.of("id", id, "days", days, "status", "PENDING");
    }

    /**
     * Decision rules: approver needs leave.approve; DEPARTMENT scope limits to
     * the approver's department (or direct reports); nobody approves their own
     * leave. Approval consumes balance and marks the days ON_LEAVE.
     */
    @Transactional
    public void decide(UUID id, boolean approve, String note) {
        AccessScope scope = Auth.require("leave.approve");
        var u = Auth.user();
        var l = jdbc.sql("""
                SELECT l.employee_id, l.leave_type_id, l.from_date, l.to_date, l.days, l.status, e.department_id, e.reporting_manager_id, t.paid
                FROM leave_request l JOIN employee e ON e.id = l.employee_id JOIN leave_type t ON t.id = l.leave_type_id WHERE l.id = ? FOR UPDATE OF l""")
                .param(id).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Leave request"));
        if (!"PENDING".equals(l.get("status"))) throw ApiException.conflict("This request was already decided");
        if (l.get("employee_id").equals(u.employeeId())) throw ApiException.forbidden("You cannot decide your own leave request");
        if (scope != AccessScope.ALL) {
            UUID myDept = u.employeeId() == null ? null : jdbc.sql("SELECT department_id FROM employee WHERE id = ?").param(u.employeeId()).query(UUID.class).optional().orElse(null);
            boolean allowed = Objects.equals(l.get("reporting_manager_id"), u.employeeId())
                    || (scope == AccessScope.DEPARTMENT && myDept != null && myDept.equals(l.get("department_id")));
            if (!allowed) throw ApiException.forbidden("This request is outside your approval scope");
        }
        LocalDate from = ((java.sql.Date) l.get("from_date")).toLocalDate(), to = ((java.sql.Date) l.get("to_date")).toLocalDate();
        UUID emp = (UUID) l.get("employee_id");
        jdbc.sql("UPDATE leave_request SET status = ?, decided_by = ?, decided_at = now(), decision_note = ? WHERE id = ?")
                .params(approve ? "APPROVED" : "REJECTED", u.userId(), note, id).update();
        if (approve) {
            jdbc.sql("""
                    INSERT INTO leave_balance (institution_id, employee_id, leave_type_id, year, allocated, used)
                    SELECT ?, ?, ?, ?, annual_quota, ? FROM leave_type WHERE id = ?
                    ON CONFLICT (employee_id, leave_type_id, year) DO UPDATE SET used = leave_balance.used + EXCLUDED.used""")
                    .params(TenantContext.requireInstitutionId(), emp, l.get("leave_type_id"), from.getYear(), l.get("days"), l.get("leave_type_id")).update();
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                jdbc.sql("""
                        INSERT INTO staff_attendance (institution_id, employee_id, work_date, method, status, remarks) VALUES (?,?,?,'SYSTEM','ON_LEAVE','Approved leave')
                        ON CONFLICT (employee_id, work_date) DO UPDATE SET status = 'ON_LEAVE' WHERE staff_attendance.check_in_at IS NULL""")
                        .params(TenantContext.requireInstitutionId(), emp, d).update();
            }
        }
        audit.record(approve ? "LEAVE_APPROVED" : "LEAVE_REJECTED", "leave_request", id, Map.of("status", "PENDING"), Map.of("status", approve ? "APPROVED" : "REJECTED"));
        events.publishEvent(new DomainEvents.LeaveDecided(TenantContext.requireInstitutionId(), id, emp, approve ? "APPROVED" : "REJECTED"));
    }

    @Transactional
    public void cancel(UUID id) {
        UUID emp = Auth.user().employeeId();
        int n = jdbc.sql("UPDATE leave_request SET status = 'CANCELLED' WHERE id = ? AND employee_id = ? AND status = 'PENDING'").params(id, emp).update();
        if (n == 0) throw ApiException.badRequest("Only your own pending requests can be cancelled");
    }

    public Map<String, Object> mine() {
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        return Map.of(
                "balances", jdbc.sql("""
                        SELECT t.id AS "leaveTypeId", t.code, t.name, t.paid, coalesce(b.allocated, 0) AS allocated, coalesce(b.used, 0) AS used,
                               coalesce(b.allocated - b.used, 0) AS available
                        FROM leave_type t LEFT JOIN leave_balance b ON b.leave_type_id = t.id AND b.employee_id = ? AND b.year = extract(year FROM current_date)
                        ORDER BY t.paid DESC, t.name""").param(emp).query().listOfRows(),
                "requests", requests(emp, null));
    }

    public List<Map<String, Object>> requests(UUID employeeId, String status) {
        return jdbc.sql("""
                SELECT l.id, e.first_name || ' ' || e.last_name AS employee, e.employee_code AS code, d.name AS department, t.name AS "leaveType",
                       l.from_date AS "fromDate", l.to_date AS "toDate", l.days, l.half_day AS "halfDay", l.reason, l.status, l.decision_note AS "decisionNote",
                       l.created_at AS "createdAt", u.full_name AS "decidedBy"
                FROM leave_request l JOIN employee e ON e.id = l.employee_id JOIN leave_type t ON t.id = l.leave_type_id
                LEFT JOIN department d ON d.id = e.department_id LEFT JOIN app_user u ON u.id = l.decided_by
                WHERE (CAST(:emp AS uuid) IS NULL OR l.employee_id = :emp) AND (CAST(:st AS text) IS NULL OR l.status = :st)
                ORDER BY l.created_at DESC LIMIT 300""").param("emp", employeeId).param("st", status).query().listOfRows();
    }

    /** Requests the caller may decide (scope-aware). */
    public List<Map<String, Object>> approvals() {
        AccessScope scope = Auth.require("leave.approve");
        var u = Auth.user();
        if (scope == AccessScope.ALL) return requests(null, "PENDING").stream().filter(r -> true).toList();
        return jdbc.sql("""
                SELECT l.id, e.first_name || ' ' || e.last_name AS employee, t.name AS "leaveType", l.from_date AS "fromDate", l.to_date AS "toDate",
                       l.days, l.reason, l.status, l.created_at AS "createdAt"
                FROM leave_request l JOIN employee e ON e.id = l.employee_id JOIN leave_type t ON t.id = l.leave_type_id
                WHERE l.status = 'PENDING' AND l.employee_id <> :me AND (e.reporting_manager_id = :me
                   OR e.department_id = (SELECT department_id FROM employee WHERE id = :me)) ORDER BY l.created_at""")
                .param("me", u.employeeId()).query().listOfRows();
    }

    public List<Map<String, Object>> types() {
        return jdbc.sql("SELECT id, code, name, annual_quota AS \"annualQuota\", paid FROM leave_type ORDER BY paid DESC, name").query().listOfRows();
    }

    public List<Map<String, Object>> calendar(LocalDate from, LocalDate to) {
        Auth.require("leave.approve");
        return jdbc.sql("""
                SELECT e.first_name || ' ' || e.last_name AS employee, d.name AS department, t.code, l.from_date AS "fromDate", l.to_date AS "toDate", l.days
                FROM leave_request l JOIN employee e ON e.id = l.employee_id JOIN leave_type t ON t.id = l.leave_type_id LEFT JOIN department d ON d.id = e.department_id
                WHERE l.status = 'APPROVED' AND l.from_date <= ? AND l.to_date >= ? ORDER BY l.from_date""").params(to, from).query().listOfRows();
    }
}
