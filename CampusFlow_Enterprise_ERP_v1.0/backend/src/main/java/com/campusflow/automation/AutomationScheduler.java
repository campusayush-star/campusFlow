package com.campusflow.automation;

import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.events.DomainEvents.TenantEvent;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.fees.FeeService;
import com.campusflow.hrms.StaffAttendanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.*;
import java.util.*;

/**
 * Time-based triggers (fee due / overdue, exam and assignment reminders, staff
 * not checked in) and the late-fine engine. Runs every 15 minutes; a
 * PostgreSQL advisory lock makes sure only one application node scans at a
 * time. Re-running is harmless: late fines are idempotent per day and every
 * workflow execution is de-duplicated by its event key. Events only turn into
 * messages for workflows the institution has explicitly enabled.
 */
@Component
public class AutomationScheduler {
    private static final Logger log = LoggerFactory.getLogger(AutomationScheduler.class);
    private static final long LOCK_KEY = 0x43465f5343484544L; // "CF_SCHED"
    static final int[] DUE_REMINDER_DAYS = {7, 3, 1};
    static final int[] OVERDUE_DAYS = {1, 7, 15, 30};

    private final JdbcClient jdbc;
    private final DataSource dataSource;
    private final AutomationEngine engine;
    private final FeeService fees;
    private final StaffAttendanceService staffAttendance;

    public AutomationScheduler(JdbcClient jdbc, DataSource dataSource, AutomationEngine engine, FeeService fees,
                               StaffAttendanceService staffAttendance) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
        this.engine = engine;
        this.fees = fees;
        this.staffAttendance = staffAttendance;
    }

    @Scheduled(initialDelayString = "${campusflow.scheduler.initial-delay:PT2M}", fixedDelayString = "${campusflow.scheduler.interval:PT15M}")
    public void scheduledRun() {
        TenantContext.asSystem(() -> {
            try (Connection c = dataSource.getConnection()) {
                boolean locked;
                try (var st = c.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
                    st.setLong(1, LOCK_KEY);
                    try (ResultSet rs = st.executeQuery()) { rs.next(); locked = rs.getBoolean(1); }
                }
                if (!locked) { log.debug("Scheduler lock held by another node"); return; }
                try {
                    List<UUID> institutions = jdbc.sql("SELECT id FROM institution WHERE status = 'ACTIVE'").query(UUID.class).list();
                    for (UUID inst : institutions) {
                        try {
                            Map<String, Object> r = TenantContext.asTenant(inst, this::runForCurrentInstitution);
                            log.info("Scheduled scan for institution {}: {}", inst, r);
                        } catch (RuntimeException e) {
                            log.error("Scheduled scan failed for institution {}: {}", inst, e.getMessage(), e);
                        }
                    }
                } finally {
                    try (var st = c.prepareStatement("SELECT pg_advisory_unlock(?)")) { st.setLong(1, LOCK_KEY); st.execute(); }
                }
            } catch (java.sql.SQLException e) {
                log.error("Scheduler could not obtain a connection: {}", e.getMessage());
            }
        });
    }

    /** Runs every time-based check for the institution in the current tenant context. */
    public Map<String, Object> runForCurrentInstitution() {
        UUID inst = TenantContext.requireInstitutionId();
        ZoneId zone = ZoneId.of(jdbc.sql("SELECT timezone FROM institution WHERE id = ?").param(inst).query(String.class).single());
        LocalDate today = LocalDate.now(zone);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", today.toString());
        result.put("lateFinesPosted", fees.applyLateFines(today));

        int dueEvents = 0, overdueEvents = 0, examEvents = 0, assignmentEvents = 0, checkInEvents = 0, deliveries = 0;
        for (int d : DUE_REMINDER_DAYS) {
            for (var r : feeLines("sf.due_date = ?", today.plusDays(d))) {
                deliveries += fire(new DomainEvents.FeeDueApproaching(inst, (UUID) r.get("id"), (UUID) r.get("student_id"),
                        ((java.sql.Date) r.get("due_date")).toLocalDate(), (BigDecimal) r.get("outstanding"), d));
                dueEvents++;
            }
        }
        for (int d : OVERDUE_DAYS) {
            for (var r : feeLines("sf.due_date = ?", today.minusDays(d))) {
                deliveries += fire(new DomainEvents.FeeOverdue(inst, (UUID) r.get("id"), (UUID) r.get("student_id"),
                        ((java.sql.Date) r.get("due_date")).toLocalDate(), (BigDecimal) r.get("outstanding"), d));
                overdueEvents++;
            }
        }
        for (var r : jdbc.sql("SELECT id, name, start_date FROM exam WHERE status IN ('SCHEDULED','MARKS_ENTRY') AND start_date BETWEEN ? AND ?")
                .params(today, today.plusDays(3)).query().listOfRows()) {
            deliveries += fire(new DomainEvents.ExamApproaching(inst, (UUID) r.get("id"), (String) r.get("name"),
                    ((java.sql.Date) r.get("start_date")).toLocalDate()));
            examEvents++;
        }
        Instant now = Instant.now();
        for (var r : jdbc.sql("""
                SELECT a.id, a.title, a.due_at, e.student_id FROM assignment a
                JOIN enrolment e ON e.section_id = a.section_id AND e.status = 'ACTIVE'
                WHERE a.status = 'PUBLISHED' AND a.due_at > ? AND a.due_at <= ?
                  AND NOT EXISTS (SELECT 1 FROM assignment_submission s WHERE s.assignment_id = a.id AND s.student_id = e.student_id)""")
                .params(java.sql.Timestamp.from(now), java.sql.Timestamp.from(now.plus(Duration.ofHours(24)))).query().listOfRows()) {
            deliveries += fire(new DomainEvents.AssignmentDueApproaching(inst, (UUID) r.get("id"), (UUID) r.get("student_id"),
                    (String) r.get("title"), ((java.sql.Timestamp) r.get("due_at")).toInstant()));
            assignmentEvents++;
        }
        int grace = jdbc.sql("SELECT COALESCE((settings->>'checkInAlertMinutes')::int, 30) FROM institution WHERE id = ?")
                .param(inst).query(Integer.class).single();
        for (var r : staffAttendance.missingCheckIns(today, grace)) {
            deliveries += fire(new DomainEvents.EmployeeNotCheckedIn(inst, (UUID) r.get("id"), today));
            checkInEvents++;
        }
        result.put("feeDueEvents", dueEvents);
        result.put("feeOverdueEvents", overdueEvents);
        result.put("examEvents", examEvents);
        result.put("assignmentEvents", assignmentEvents);
        result.put("notCheckedInEvents", checkInEvents);
        result.put("notificationsQueued", deliveries);
        return result;
    }

    private List<Map<String, Object>> feeLines(String where, LocalDate date) {
        return jdbc.sql("SELECT sf.id, sf.student_id, sf.due_date, (sf.amount - sf.concession_amount + sf.fine_amount - sf.fine_waived - sf.paid_amount) AS outstanding "
                        + "FROM student_fee sf JOIN student s ON s.id = sf.student_id WHERE s.lifecycle_status = 'ENROLLED' AND sf.status IN ('DUE','PARTIAL') AND " + where)
                .param(date).query().listOfRows();
    }

    private int fire(TenantEvent event) {
        try {
            return engine.handle(event);
        } catch (RuntimeException e) {
            log.warn("Automation event {} failed: {}", event.eventKey(), e.getMessage());
            return 0;
        }
    }
}
