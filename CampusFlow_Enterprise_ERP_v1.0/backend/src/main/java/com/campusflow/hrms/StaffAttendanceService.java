package com.campusflow.hrms;

import com.campusflow.audit.AuditService;
import com.campusflow.common.crypto.Hashing;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/**
 * Staff check-in/out. Location is requested by the browser only at the
 * moment of a check-in (explicit device permission), compared with the
 * campus geofence, and stored once with that event. There is no background
 * or continuous tracking.
 */
@Service
public class StaffAttendanceService {
    private final JdbcClient jdbc;
    private final AuditService audit;

    public StaffAttendanceService(JdbcClient jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public record CheckIn(String method, Double latitude, Double longitude, Double accuracyMetres, String qrToken, String remarks) {}

    record Shift(LocalTime start, LocalTime end, int grace, int halfDayMinutes, String weeklyOffs) {}

    Shift shiftFor(UUID employeeId, LocalDate date) {
        return jdbc.sql("""
                SELECT s.start_time, s.end_time, s.grace_minutes, s.half_day_minutes, s.weekly_offs FROM employee_shift es JOIN shift s ON s.id = es.shift_id
                WHERE es.employee_id = ? AND es.effective_from <= ? AND (es.effective_to IS NULL OR es.effective_to >= ?) ORDER BY es.effective_from DESC LIMIT 1""")
                .params(employeeId, date, date)
                .query((rs, i) -> new Shift(rs.getTime(1).toLocalTime(), rs.getTime(2).toLocalTime(), rs.getInt(3), rs.getInt(4), rs.getString(5)))
                .optional().orElse(new Shift(LocalTime.of(9, 0), LocalTime.of(17, 0), 10, 240, "SUN"));
    }

    ZoneId zone() { return ZoneId.of(jdbc.sql("SELECT timezone FROM institution").query(String.class).single()); }

    @Transactional
    public Map<String, Object> checkIn(CheckIn in) {
        Auth.require("staff_attendance.self");
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        UUID inst = TenantContext.requireInstitutionId();
        ZonedDateTime now = ZonedDateTime.now(zone());
        LocalDate today = now.toLocalDate();
        var existing = jdbc.sql("SELECT check_in_at FROM staff_attendance WHERE employee_id = ? AND work_date = ?").params(emp, today)
                .query().listOfRows().stream().findFirst();
        if (existing.isPresent() && existing.get().get("check_in_at") != null) throw ApiException.conflict("You have already checked in today");
        UUID campus = jdbc.sql("SELECT campus_id FROM employee WHERE id = ?").param(emp).query(UUID.class).single();
        Integer distance = null;
        String method = in.method() == null ? "GEOFENCE" : in.method().toUpperCase();
        switch (method) {
            case "GEOFENCE" -> {
                if (in.latitude() == null || in.longitude() == null) throw ApiException.badRequest("Location permission is needed for geofenced check-in. Use QR check-in instead.");
                var fences = jdbc.sql("SELECT name, latitude, longitude, radius_m FROM geofence WHERE campus_id = ? AND active").param(campus).query().listOfRows();
                if (fences.isEmpty()) throw ApiException.badRequest("No geofence is configured for your campus");
                double best = Double.MAX_VALUE; int radius = 0;
                for (var f : fences) {
                    double d = Geo.distanceMetres(in.latitude(), in.longitude(), ((BigDecimal) f.get("latitude")).doubleValue(), ((BigDecimal) f.get("longitude")).doubleValue());
                    if (d < best) { best = d; radius = (Integer) f.get("radius_m"); }
                }
                distance = (int) Math.round(best);
                double tolerance = Math.min(in.accuracyMetres() == null ? 0 : in.accuracyMetres(), 50);
                if (best > radius + tolerance) {
                    throw ApiException.unprocessable("OUTSIDE_GEOFENCE", "You appear to be " + distance + " m from campus (allowed " + radius + " m). Move closer, use QR check-in, or request a manual entry.");
                }
            }
            case "QR" -> {
                if (in.qrToken() == null) throw ApiException.badRequest("Scan the campus QR code");
                Long ok = jdbc.sql("SELECT count(*) FROM attendance_qr_token WHERE token_hash = ? AND campus_id = ? AND now() BETWEEN valid_from AND valid_until")
                        .params(Hashing.sha256Hex(in.qrToken()), campus).query(Long.class).single();
                if (ok == 0) throw ApiException.unprocessable("QR_INVALID", "The QR code is not valid for your campus or has expired");
            }
            case "MANUAL" -> {
                if (in.remarks() == null || in.remarks().isBlank()) throw ApiException.badRequest("Explain why a manual entry is needed");
            }
            case "FACE" -> throw ApiException.unprocessable("FACE_NOT_CONFIGURED", "Facial verification is not enabled for this institution. Use geofence or QR check-in.");
            default -> throw ApiException.badRequest("Unsupported method");
        }
        Shift shift = shiftFor(emp, today);
        int late = (int) Math.max(0, Duration.between(shift.start().plusMinutes(shift.grace()), now.toLocalTime()).toMinutes());
        String status = late > 0 ? "LATE" : "PRESENT";
        String approval = "MANUAL".equals(method) ? "PENDING" : "AUTO";
        jdbc.sql("""
                INSERT INTO staff_attendance (institution_id, employee_id, work_date, check_in_at, method, check_in_lat, check_in_lng, distance_m, status, late_minutes, approval_status, remarks)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT (employee_id, work_date) DO UPDATE SET check_in_at = EXCLUDED.check_in_at, method = EXCLUDED.method, check_in_lat = EXCLUDED.check_in_lat,
                   check_in_lng = EXCLUDED.check_in_lng, distance_m = EXCLUDED.distance_m, status = EXCLUDED.status, late_minutes = EXCLUDED.late_minutes,
                   approval_status = EXCLUDED.approval_status, remarks = EXCLUDED.remarks""")
                .params(inst, emp, today, now.toOffsetDateTime(), method, in.latitude(), in.longitude(), distance, status, late, approval, in.remarks()).update();
        return Map.of("status", status, "lateMinutes", late, "method", method, "approval", approval, "distanceMetres", distance == null ? -1 : distance,
                "checkInAt", now.toOffsetDateTime().toString());
    }

    @Transactional
    public Map<String, Object> checkOut(Integer breakMinutes) {
        Auth.require("staff_attendance.self");
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        ZonedDateTime now = ZonedDateTime.now(zone());
        LocalDate today = now.toLocalDate();
        var rec = jdbc.sql("SELECT id, check_in_at, check_out_at, status FROM staff_attendance WHERE employee_id = ? AND work_date = ? FOR UPDATE")
                .params(emp, today).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.badRequest("Check in before checking out"));
        if (rec.get("check_out_at") != null) throw ApiException.conflict("You have already checked out today");
        Shift shift = shiftFor(emp, today);
        OffsetDateTime in = com.campusflow.common.util.Times.odt(rec.get("check_in_at"));
        int brk = breakMinutes == null ? shift.halfDayMinutes() > 0 ? 30 : 0 : Math.max(0, breakMinutes);
        long worked = Duration.between(in, now.toOffsetDateTime()).toMinutes() - brk;
        int overtime = (int) Math.max(0, Duration.between(shift.end(), now.toLocalTime()).toMinutes());
        int early = (int) Math.max(0, Duration.between(now.toLocalTime(), shift.end()).toMinutes());
        String status = worked < shift.halfDayMinutes() ? "HALF_DAY" : (String) rec.get("status");
        jdbc.sql("UPDATE staff_attendance SET check_out_at = ?, overtime_minutes = ?, early_exit_minutes = ?, break_minutes = ?, status = ? WHERE id = ?")
                .params(now.toOffsetDateTime(), overtime >= 30 ? overtime : 0, early, brk, status, rec.get("id")).update();
        return Map.of("status", status, "workedMinutes", worked, "overtimeMinutes", overtime >= 30 ? overtime : 0, "earlyExitMinutes", early);
    }

    public Map<String, Object> my(YearMonth month) {
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        return employeeMonth(emp, month);
    }

    public Map<String, Object> employeeMonth(UUID emp, YearMonth month) {
        var rows = jdbc.sql("""
                SELECT work_date AS date, to_char(check_in_at AT TIME ZONE 'Asia/Kolkata', 'HH12:MI AM') AS "checkIn",
                       to_char(check_out_at AT TIME ZONE 'Asia/Kolkata', 'HH12:MI AM') AS "checkOut", method, status, late_minutes AS "lateMinutes",
                       overtime_minutes AS "overtimeMinutes", approval_status AS approval, distance_m AS "distance", remarks
                FROM staff_attendance WHERE employee_id = ? AND work_date BETWEEN ? AND ? ORDER BY work_date DESC""")
                .params(emp, month.atDay(1), month.atEndOfMonth()).query().listOfRows();
        Map<String, Long> counts = new TreeMap<>();
        rows.forEach(r -> counts.merge((String) r.get("status"), 1L, Long::sum));
        var today = jdbc.sql("SELECT status, check_in_at IS NOT NULL AS \"checkedIn\", check_out_at IS NOT NULL AS \"checkedOut\" FROM staff_attendance WHERE employee_id = ? AND work_date = current_date")
                .param(emp).query().listOfRows().stream().findFirst().orElse(Map.of("status", "NOT_MARKED", "checkedIn", false, "checkedOut", false));
        Shift s = shiftFor(emp, LocalDate.now());
        return Map.of("records", rows, "counts", counts, "today", today,
                "shift", Map.of("start", s.start().toString(), "end", s.end().toString(), "grace", s.grace(), "weeklyOffs", s.weeklyOffs()));
    }

    public Map<String, Object> register(LocalDate date) {
        Auth.require("staff_attendance.manage");
        var rows = jdbc.sql("""
                SELECT e.id, e.employee_code AS code, e.first_name || ' ' || e.last_name AS name, e.staff_category AS category, d.name AS department,
                       sa.status, sa.method, to_char(sa.check_in_at AT TIME ZONE 'Asia/Kolkata', 'HH12:MI AM') AS "checkIn",
                       to_char(sa.check_out_at AT TIME ZONE 'Asia/Kolkata', 'HH12:MI AM') AS "checkOut", sa.late_minutes AS "lateMinutes",
                       sa.overtime_minutes AS "overtimeMinutes", sa.approval_status AS approval, sa.distance_m AS distance, sa.remarks, sa.id AS "recordId"
                FROM employee e LEFT JOIN staff_attendance sa ON sa.employee_id = e.id AND sa.work_date = ? LEFT JOIN department d ON d.id = e.department_id
                WHERE e.status = 'ACTIVE' ORDER BY sa.status NULLS FIRST, e.first_name""").param(date).query().listOfRows();
        Map<String, Long> counts = new TreeMap<>();
        rows.forEach(r -> counts.merge(r.get("status") == null ? "NOT_MARKED" : (String) r.get("status"), 1L, Long::sum));
        return Map.of("date", date.toString(), "rows", rows, "counts", counts);
    }

    @Transactional
    public void approveManual(UUID recordId, boolean approve) {
        Auth.require("staff_attendance.manage");
        var r = jdbc.sql("SELECT employee_id, approval_status FROM staff_attendance WHERE id = ?").param(recordId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Attendance record"));
        if (r.get("employee_id").equals(Auth.user().employeeId())) throw ApiException.forbidden("You cannot approve your own attendance");
        jdbc.sql("UPDATE staff_attendance SET approval_status = ?, approved_by = ?, status = CASE WHEN ? THEN status ELSE 'ABSENT' END WHERE id = ?")
                .params(approve ? "APPROVED" : "REJECTED", Auth.user().userId(), approve, recordId).update();
        audit.record(approve ? "MANUAL_ATTENDANCE_APPROVED" : "MANUAL_ATTENDANCE_REJECTED", "staff_attendance", recordId, null, null);
    }

    /** Rotating campus QR (valid for 2 minutes). Only the hash is stored. */
    @Transactional
    public Map<String, Object> issueQr(UUID campusId) {
        Auth.require("staff_attendance.manage");
        String token = Hashing.randomToken(18);
        OffsetDateTime now = OffsetDateTime.now();
        jdbc.sql("INSERT INTO attendance_qr_token (institution_id, campus_id, token_hash, valid_from, valid_until, created_by) VALUES (?,?,?,?,?,?)")
                .params(TenantContext.requireInstitutionId(), campusId, Hashing.sha256Hex(token), now, now.plusMinutes(2), Auth.user().userId()).update();
        return Map.of("token", token, "validUntil", now.plusMinutes(2).toString(),
                "qrDataUrl", com.campusflow.fees.PaymentServiceQr.qr("campusflow-checkin:" + token));
    }

    public List<Map<String, Object>> geofences() {
        Auth.require("staff_attendance.manage");
        return jdbc.sql("SELECT g.id, g.name, g.latitude, g.longitude, g.radius_m AS \"radius\", g.active, c.name AS campus FROM geofence g JOIN campus c ON c.id = g.campus_id ORDER BY c.name")
                .query().listOfRows();
    }

    @Transactional
    public UUID saveGeofence(UUID campusId, String name, BigDecimal lat, BigDecimal lng, int radius) {
        Auth.require("staff_attendance.manage");
        if (radius < 20 || radius > 5000) throw ApiException.badRequest("Radius must be between 20 and 5000 metres");
        UUID id = jdbc.sql("INSERT INTO geofence (institution_id, campus_id, name, latitude, longitude, radius_m) VALUES (?,?,?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), campusId, name, lat, lng, radius).query(UUID.class).single();
        audit.record("GEOFENCE_CREATED", "geofence", id, null, Map.of("campusId", campusId, "radius", radius));
        return id;
    }

    /** Employees on duty today with no check-in after shift start + grace (excludes leave / weekly off). */
    public List<Map<String, Object>> missingCheckIns(LocalDate date, int minutesAfterStart) {
        String dow = date.getDayOfWeek().name().substring(0, 3);
        return jdbc.sql("""
                SELECT e.id, e.first_name || ' ' || e.last_name AS name, s.start_time FROM employee e
                JOIN LATERAL (SELECT sh.* FROM employee_shift es JOIN shift sh ON sh.id = es.shift_id WHERE es.employee_id = e.id
                              AND es.effective_from <= :d AND (es.effective_to IS NULL OR es.effective_to >= :d) ORDER BY es.effective_from DESC LIMIT 1) s ON TRUE
                WHERE e.status = 'ACTIVE' AND position(:dow IN s.weekly_offs) = 0
                  AND NOT EXISTS (SELECT 1 FROM staff_attendance sa WHERE sa.employee_id = e.id AND sa.work_date = :d)
                  AND NOT EXISTS (SELECT 1 FROM holiday h WHERE h.holiday_date = :d)
                  AND NOT EXISTS (SELECT 1 FROM leave_request l WHERE l.employee_id = e.id AND l.status = 'APPROVED' AND :d BETWEEN l.from_date AND l.to_date)
                  AND (:d < CAST(:today AS date) OR s.start_time + make_interval(mins => :mins) < CAST(:nowt AS time))""")
                .param("today", LocalDate.now(zone())).param("nowt", LocalTime.now(zone())).param("d", date).param("dow", dow).param("mins", minutesAfterStart).query().listOfRows();
    }
}
