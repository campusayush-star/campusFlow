package com.campusflow.operations;

import com.campusflow.audit.AuditService;
import com.campusflow.common.crypto.FieldEncryptor;
import com.campusflow.common.security.Auth;
import com.campusflow.common.security.CurrentUser;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import com.campusflow.student.StudentAccess;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Hostel, transport, library, activities, maintenance/assets and support cases. */
@Service
public class OperationsService {
    static final BigDecimal LIBRARY_FINE_PER_DAY = new BigDecimal("2.00");

    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final AuditService audit;
    private final FieldEncryptor encryptor;

    public OperationsService(JdbcClient jdbc, StudentAccess access, AuditService audit, FieldEncryptor encryptor) {
        this.jdbc = jdbc;
        this.access = access;
        this.audit = audit;
        this.encryptor = encryptor;
    }

    private UUID inst() { return TenantContext.requireInstitutionId(); }

    // ------------------------------------------------------------------ hostel
    public Map<String, Object> hostels() {
        Auth.require("hostel.manage");
        var hostels = jdbc.sql("""
                SELECT h.id, h.name, h.gender_policy AS "genderPolicy", c.name AS campus,
                       e.first_name || ' ' || e.last_name AS warden,
                       (SELECT COALESCE(sum(capacity),0) FROM hostel_room r WHERE r.hostel_id = h.id) AS capacity,
                       (SELECT count(*) FROM hostel_allocation a JOIN hostel_room r ON r.id = a.room_id WHERE r.hostel_id = h.id AND a.status = 'ACTIVE') AS occupied
                FROM hostel h JOIN campus c ON c.id = h.campus_id LEFT JOIN employee e ON e.id = h.warden_employee_id ORDER BY h.name""").query().listOfRows();
        var rooms = jdbc.sql("""
                SELECT r.id, r.hostel_id AS "hostelId", r.room_no AS "roomNo", r.floor, r.capacity, r.room_type AS "roomType",
                       (SELECT count(*) FROM hostel_allocation a WHERE a.room_id = r.id AND a.status = 'ACTIVE') AS occupied
                FROM hostel_room r ORDER BY r.room_no""").query().listOfRows();
        return Map.of("hostels", hostels, "rooms", rooms);
    }

    public List<Map<String, Object>> hostelAllocations(UUID hostelId) {
        var f = access.filter("hostel.read");
        return f.bind(jdbc.sql("""
                SELECT a.id, s.id AS "studentId", s.first_name || ' ' || s.last_name AS student, s.admission_no AS "admissionNo",
                       h.name AS hostel, r.room_no AS "roomNo", a.bed_label AS bed, a.meal_plan AS "mealPlan", a.check_in_date AS "checkIn", a.status
                FROM hostel_allocation a JOIN hostel_room r ON r.id = a.room_id JOIN hostel h ON h.id = r.hostel_id JOIN student s ON s.id = a.student_id
                WHERE a.status = 'ACTIVE' AND (CAST(:h AS uuid) IS NULL OR h.id = :h) AND\s""" + f.sql() + " ORDER BY h.name, r.room_no, a.bed_label")
                .param("h", hostelId)).query().listOfRows();
    }

    @Transactional
    public UUID allocateBed(UUID roomId, UUID studentId, String bed, String mealPlan) {
        Auth.require("hostel.manage");
        var room = jdbc.sql("""
                SELECT r.capacity, h.gender_policy, (SELECT count(*) FROM hostel_allocation a WHERE a.room_id = r.id AND a.status = 'ACTIVE') AS used
                FROM hostel_room r JOIN hostel h ON h.id = r.hostel_id WHERE r.id = ? FOR UPDATE OF r""").param(roomId)
                .query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Room"));
        if (((Number) room.get("used")).intValue() >= ((Number) room.get("capacity")).intValue()) throw ApiException.conflict("Room is full");
        String gender = jdbc.sql("SELECT gender FROM student WHERE id = ?").param(studentId).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Student"));
        String policy = (String) room.get("gender_policy");
        if (("BOYS".equals(policy) && !"MALE".equals(gender)) || ("GIRLS".equals(policy) && !"FEMALE".equals(gender)))
            throw ApiException.unprocessable("GENDER_POLICY", "Hostel gender policy does not match the student");
        try {
            UUID id = jdbc.sql("""
                    INSERT INTO hostel_allocation (institution_id, room_id, student_id, bed_label, meal_plan, check_in_date)
                    VALUES (?,?,?,?,?,current_date) RETURNING id""")
                    .params(inst(), roomId, studentId, bed, Optional.ofNullable(mealPlan).orElse("VEG")).query(UUID.class).single();
            jdbc.sql("UPDATE student SET is_hosteller = true WHERE id = ?").param(studentId).update();
            audit.record("HOSTEL_ALLOCATED", "hostel_allocation", id, null, Map.of("room", roomId, "bed", bed));
            return id;
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw ApiException.conflict("Bed already occupied or student already has a bed");
        }
    }

    @Transactional
    public void vacate(UUID allocationId) {
        Auth.require("hostel.manage");
        UUID sid = jdbc.sql("UPDATE hostel_allocation SET status = 'CHECKED_OUT', check_out_date = current_date WHERE id = ? AND status = 'ACTIVE' RETURNING student_id")
                .param(allocationId).query(UUID.class).optional().orElseThrow(() -> ApiException.conflict("Allocation is not active"));
        jdbc.sql("UPDATE student SET is_hosteller = false WHERE id = ?").param(sid).update();
        audit.record("HOSTEL_VACATED", "hostel_allocation", allocationId, null, null);
    }

    // --------------------------------------------------------------- transport
    public Map<String, Object> transport() {
        Auth.require("transport.manage");
        var routes = jdbc.sql("""
                SELECT r.id, r.code, r.name, v.registration_no AS vehicle, v.capacity, de.first_name || ' ' || de.last_name AS driver,
                       ce.first_name || ' ' || ce.last_name AS conductor,
                       (SELECT count(*) FROM transport_allocation a WHERE a.route_id = r.id AND a.status = 'ACTIVE') AS riders
                FROM transport_route r LEFT JOIN vehicle v ON v.id = r.vehicle_id LEFT JOIN employee de ON de.id = r.driver_employee_id
                LEFT JOIN employee ce ON ce.id = r.conductor_employee_id ORDER BY r.code""").query().listOfRows();
        var stops = jdbc.sql("SELECT id, route_id AS \"routeId\", name, sequence, pickup_time AS \"pickupTime\", drop_time AS \"dropTime\" FROM route_stop ORDER BY route_id, sequence").query().listOfRows();
        var vehicles = jdbc.sql("""
                SELECT id, registration_no AS "registrationNo", vehicle_type AS type, capacity, insurance_valid_until AS "insuranceUntil",
                       fitness_valid_until AS "fitnessUntil", permit_valid_until AS "permitUntil",
                       LEAST(insurance_valid_until, fitness_valid_until, permit_valid_until) - current_date AS "daysToFirstExpiry"
                FROM vehicle ORDER BY registration_no""").query().listOfRows();
        return Map.of("routes", routes, "stops", stops, "vehicles", vehicles);
    }

    public List<Map<String, Object>> transportAllocations(UUID routeId) {
        var f = access.filter("transport.read");
        return f.bind(jdbc.sql("""
                SELECT a.id, s.id AS "studentId", s.first_name || ' ' || s.last_name AS student, r.code AS route, r.name AS "routeName",
                       st.name AS stop, st.pickup_time AS "pickupTime", st.drop_time AS "dropTime", v.registration_no AS vehicle
                FROM transport_allocation a JOIN student s ON s.id = a.student_id JOIN transport_route r ON r.id = a.route_id
                JOIN route_stop st ON st.id = a.stop_id LEFT JOIN vehicle v ON v.id = r.vehicle_id
                WHERE a.status = 'ACTIVE' AND (CAST(:r AS uuid) IS NULL OR r.id = :r) AND\s""" + f.sql() + " ORDER BY r.code, st.sequence")
                .param("r", routeId)).query().listOfRows();
    }

    @Transactional
    public UUID allocateTransport(UUID studentId, UUID routeId, UUID stopId) {
        Auth.require("transport.manage");
        var cap = jdbc.sql("""
                SELECT v.capacity, (SELECT count(*) FROM transport_allocation a WHERE a.route_id = r.id AND a.status = 'ACTIVE') AS used,
                       EXISTS (SELECT 1 FROM route_stop st WHERE st.id = ? AND st.route_id = r.id) AS stop_ok
                FROM transport_route r LEFT JOIN vehicle v ON v.id = r.vehicle_id WHERE r.id = ?""").params(stopId, routeId)
                .query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Route"));
        if (!(Boolean) cap.get("stop_ok")) throw ApiException.badRequest("Stop is not on this route");
        if (cap.get("capacity") != null && ((Number) cap.get("used")).intValue() >= ((Number) cap.get("capacity")).intValue())
            throw ApiException.conflict("Vehicle capacity reached on this route");
        jdbc.sql("UPDATE transport_allocation SET status = 'ENDED' WHERE student_id = ? AND status = 'ACTIVE'").param(studentId).update();
        UUID id = jdbc.sql("INSERT INTO transport_allocation (institution_id, student_id, route_id, stop_id, from_date) VALUES (?,?,?,?,current_date) RETURNING id")
                .params(inst(), studentId, routeId, stopId).query(UUID.class).single();
        jdbc.sql("UPDATE student SET uses_transport = true WHERE id = ?").param(studentId).update();
        audit.record("TRANSPORT_ALLOCATED", "transport_allocation", id, null, Map.of("route", routeId, "stop", stopId));
        return id;
    }

    @Transactional
    public UUID addStop(UUID routeId, String name, int sequence, LocalTime pickup, LocalTime drop) {
        Auth.require("transport.manage");
        return jdbc.sql("INSERT INTO route_stop (institution_id, route_id, name, sequence, pickup_time, drop_time) VALUES (?,?,?,?,?,?) RETURNING id")
                .params(inst(), routeId, name, sequence, pickup, drop).query(UUID.class).single();
    }

    @Transactional
    public UUID vehicleLog(UUID vehicleId, String type, LocalDate date, BigDecimal amount, Integer odometer, String notes) {
        Auth.require("transport.manage");
        return jdbc.sql("INSERT INTO vehicle_log (institution_id, vehicle_id, log_type, log_date, amount, odometer_km, notes) VALUES (?,?,?,?,?,?,?) RETURNING id")
                .params(inst(), vehicleId, type, date, amount == null ? BigDecimal.ZERO : amount, odometer, notes).query(UUID.class).single();
    }

    // ----------------------------------------------------------------- library
    public List<Map<String, Object>> books(String q) {
        Auth.require("library.read");
        return jdbc.sql("""
                SELECT id, isbn, title, author, category, copies_total AS "copiesTotal", copies_available AS "copiesAvailable", is_digital AS digital
                FROM library_book WHERE CAST(:q AS text) IS NULL OR title ILIKE '%' || :q || '%' OR author ILIKE '%' || :q || '%' OR isbn = :q
                ORDER BY title LIMIT 200""").param("q", q == null || q.isBlank() ? null : q.trim()).query().listOfRows();
    }

    @Transactional
    public UUID addBook(String isbn, String title, String author, String category, int copies, boolean digital) {
        Auth.require("library.manage");
        if (copies < 0) throw ApiException.badRequest("Copies cannot be negative");
        return jdbc.sql("INSERT INTO library_book (institution_id, isbn, title, author, category, copies_total, copies_available, is_digital) VALUES (?,?,?,?,?,?,?,?) RETURNING id")
                .params(inst(), isbn, title, author, category, copies, copies, digital).query(UUID.class).single();
    }

    public List<Map<String, Object>> issues(boolean openOnly) {
        AccessScopeView view = libraryView();
        return jdbc.sql("""
                SELECT i.id, b.title, b.author, i.issued_on AS "issuedOn", i.due_on AS "dueOn", i.returned_on AS "returnedOn", i.renewals, i.fine_amount AS fine,
                       COALESCE(s.first_name || ' ' || s.last_name, e.first_name || ' ' || e.last_name) AS borrower,
                       CASE WHEN i.student_id IS NOT NULL THEN 'STUDENT' ELSE 'STAFF' END AS "borrowerType",
                       GREATEST(0, (COALESCE(i.returned_on, current_date) - i.due_on)) AS "daysOverdue"
                FROM library_issue i JOIN library_book b ON b.id = i.book_id LEFT JOIN student s ON s.id = i.student_id LEFT JOIN employee e ON e.id = i.employee_id
                WHERE (NOT :open OR i.returned_on IS NULL) AND (:all OR i.student_id = :sid OR i.employee_id = :eid
                       OR i.student_id IN (SELECT student_id FROM student_guardian WHERE guardian_id = :gid))
                ORDER BY i.returned_on NULLS FIRST, i.due_on LIMIT 500""")
                .param("open", openOnly).param("all", view.all()).param("sid", view.studentId()).param("eid", view.employeeId()).param("gid", view.guardianId())
                .query().listOfRows();
    }

    record AccessScopeView(boolean all, UUID studentId, UUID employeeId, UUID guardianId) {}

    private AccessScopeView libraryView() {
        CurrentUser u = Auth.user();
        if (u.has("library.manage")) return new AccessScopeView(true, null, null, null);
        Auth.require("library.read");
        return new AccessScopeView(false, u.studentId(), u.employeeId(), u.guardianId());
    }

    @Transactional
    public UUID issueBook(UUID bookId, UUID studentId, UUID employeeId, int days) {
        Auth.require("library.manage");
        if ((studentId == null) == (employeeId == null)) throw ApiException.badRequest("Choose either a student or a staff member");
        int n = jdbc.sql("UPDATE library_book SET copies_available = copies_available - 1 WHERE id = ? AND copies_available > 0").param(bookId).update();
        if (n == 0) throw ApiException.conflict("No copies available");
        Long open = jdbc.sql("SELECT count(*) FROM library_issue WHERE returned_on IS NULL AND (student_id = ? OR employee_id = ?)")
                .params(studentId, employeeId).query(Long.class).single();
        if (open >= 3) throw ApiException.conflict("Borrower already has 3 books issued");
        UUID id = jdbc.sql("INSERT INTO library_issue (institution_id, book_id, student_id, employee_id, issued_on, due_on) VALUES (?,?,?,?,current_date,current_date + ?) RETURNING id")
                .params(inst(), bookId, studentId, employeeId, Math.max(1, Math.min(days, 60))).query(UUID.class).single();
        audit.record("BOOK_ISSUED", "library_issue", id, null, Map.of("book", bookId));
        return id;
    }

    @Transactional
    public Map<String, Object> returnBook(UUID issueId) {
        Auth.require("library.manage");
        var i = jdbc.sql("SELECT book_id, due_on, returned_on FROM library_issue WHERE id = ? FOR UPDATE").param(issueId)
                .query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Issue"));
        if (i.get("returned_on") != null) throw ApiException.conflict("Already returned");
        long late = Math.max(0, ChronoUnit.DAYS.between(((java.sql.Date) i.get("due_on")).toLocalDate(), LocalDate.now()));
        BigDecimal fine = LIBRARY_FINE_PER_DAY.multiply(BigDecimal.valueOf(late));
        jdbc.sql("UPDATE library_issue SET returned_on = current_date, fine_amount = ? WHERE id = ?").params(fine, issueId).update();
        jdbc.sql("UPDATE library_book SET copies_available = copies_available + 1 WHERE id = ?").param(i.get("book_id")).update();
        audit.record("BOOK_RETURNED", "library_issue", issueId, null, Map.of("fine", fine));
        return Map.of("daysLate", late, "fine", fine);
    }

    @Transactional
    public void renew(UUID issueId) {
        Auth.require("library.manage");
        int n = jdbc.sql("UPDATE library_issue SET due_on = due_on + 14, renewals = renewals + 1 WHERE id = ? AND returned_on IS NULL AND renewals < 2").param(issueId).update();
        if (n == 0) throw ApiException.conflict("Cannot renew (returned or renewal limit reached)");
    }

    // -------------------------------------------------------------- activities
    public List<Map<String, Object>> activities() {
        Auth.require("academic.read");
        return jdbc.sql("""
                SELECT a.id, a.name, a.category, a.fee_amount AS fee, e.first_name || ' ' || e.last_name AS coordinator,
                       (SELECT count(*) FROM activity_participation p WHERE p.activity_id = a.id) AS participants
                FROM activity a LEFT JOIN employee e ON e.id = a.coordinator_employee_id ORDER BY a.category, a.name""").query().listOfRows();
    }

    @Transactional
    public void addParticipant(UUID activityId, UUID studentId, String achievement) {
        Auth.require("operations.manage");
        jdbc.sql("""
                INSERT INTO activity_participation (activity_id, student_id, institution_id, achievement) VALUES (?,?,?,?)
                ON CONFLICT (activity_id, student_id) DO UPDATE SET achievement = EXCLUDED.achievement""")
                .params(activityId, studentId, inst(), achievement).update();
    }

    // ------------------------------------------------------ maintenance/assets
    public Map<String, Object> facilities() {
        Auth.require("operations.manage");
        return Map.of(
                "requests", jdbc.sql("""
                        SELECT m.id, m.title, m.location, m.priority, m.status, m.created_at AS "createdAt", a.tag AS asset, u.full_name AS "reportedBy"
                        FROM maintenance_request m LEFT JOIN asset a ON a.id = m.asset_id LEFT JOIN app_user u ON u.id = m.reported_by
                        ORDER BY (m.status IN ('RESOLVED','CLOSED')), CASE m.priority WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END, m.created_at DESC""").query().listOfRows(),
                "assets", jdbc.sql("SELECT id, tag, name, category, location, status FROM asset ORDER BY tag").query().listOfRows());
    }

    @Transactional
    public UUID reportMaintenance(String title, String location, String priority, UUID assetId) {
        Auth.user();
        if (title == null || title.isBlank() || location == null || location.isBlank()) throw ApiException.badRequest("Title and location are required");
        return jdbc.sql("INSERT INTO maintenance_request (institution_id, title, location, priority, asset_id, reported_by) VALUES (?,?,?,?,?,?) RETURNING id")
                .params(inst(), title, location, Optional.ofNullable(priority).orElse("MEDIUM"), assetId, Auth.user().userId()).query(UUID.class).single();
    }

    @Transactional
    public void maintenanceStatus(UUID id, String status) {
        Auth.require("operations.manage");
        if (!Set.of("OPEN", "ASSIGNED", "RESOLVED", "CLOSED").contains(status)) throw ApiException.badRequest("Invalid status");
        jdbc.sql("UPDATE maintenance_request SET status = ? WHERE id = ?").params(status, id).update();
    }

    // ------------------------------------------------------------ support cases
    static final Set<String> RESTRICTED_CATEGORIES = Set.of("COUNSELLING", "ANTI_RAGGING", "GRIEVANCE");

    @Transactional
    public UUID raiseCase(UUID studentId, String category, String subject, String details) {
        CurrentUser u = Auth.user();
        if (details == null || details.isBlank()) throw ApiException.badRequest("Details are required");
        if (studentId != null && !u.has("wellbeing.manage")) {
            if (u.studentId() != null && !u.studentId().equals(studentId)) throw ApiException.notFound("Student");
            if (u.guardianId() != null) access.assertAccess("student.read", studentId);
        }
        if (studentId == null) studentId = u.studentId();
        boolean restricted = RESTRICTED_CATEGORIES.contains(category);
        UUID id = jdbc.sql("""
                INSERT INTO support_case (institution_id, student_id, raised_by_user_id, category, subject, details_enc, restricted)
                VALUES (?,?,?,?,?,?,?) RETURNING id""")
                .params(inst(), studentId, u.userId(), category, subject, encryptor.encrypt(details), restricted).query(UUID.class).single();
        audit.record("CASE_RAISED", "support_case", id, null, Map.of("category", category, "restricted", restricted));
        return id;
    }

    public List<Map<String, Object>> cases() {
        CurrentUser u = Auth.user();
        boolean wellbeing = u.has("wellbeing.manage");
        boolean ops = u.has("operations.manage");
        var rows = jdbc.sql("""
                SELECT c.id, c.category, c.subject, c.status, c.restricted, c.created_at AS "createdAt", c.details_enc,
                       s.first_name || ' ' || s.last_name AS student, ru.full_name AS "raisedBy", au.full_name AS "assignedTo", c.raised_by_user_id
                FROM support_case c LEFT JOIN student s ON s.id = c.student_id LEFT JOIN app_user ru ON ru.id = c.raised_by_user_id
                LEFT JOIN app_user au ON au.id = c.assigned_to
                WHERE :wb OR (:ops AND NOT c.restricted) OR c.raised_by_user_id = :uid
                ORDER BY c.created_at DESC LIMIT 300""").param("wb", wellbeing).param("ops", ops).param("uid", u.userId()).query().listOfRows();
        List<Map<String, Object>> out = new ArrayList<>();
        for (var r : rows) {
            var m = new LinkedHashMap<>(r);
            String enc = (String) m.remove("details_enc");
            boolean own = u.userId().equals(m.remove("raised_by_user_id"));
            boolean restricted = Boolean.TRUE.equals(r.get("restricted"));
            boolean canSee = own || wellbeing || (ops && !restricted);
            m.put("details", canSee ? encryptor.decrypt(enc) : null);
            out.add(m);
        }
        if (wellbeing && out.stream().anyMatch(m -> Boolean.TRUE.equals(m.get("restricted"))))
            audit.record("RESTRICTED_CASES_VIEWED", "support_case", null, null, Map.of("count", out.size()));
        return out;
    }

    @Transactional
    public void updateCase(UUID id, String status, UUID assignTo) {
        CurrentUser u = Auth.user();
        boolean restricted = jdbc.sql("SELECT restricted FROM support_case WHERE id = ?").param(id).query(Boolean.class).optional()
                .orElseThrow(() -> ApiException.notFound("Case"));
        if (restricted ? !u.has("wellbeing.manage") : !(u.has("operations.manage") || u.has("wellbeing.manage")))
            throw ApiException.forbidden("Not permitted to manage this case");
        jdbc.sql("UPDATE support_case SET status = COALESCE(?, status), assigned_to = COALESCE(?, assigned_to) WHERE id = ?").params(status, assignTo, id).update();
        audit.record("CASE_UPDATED", "support_case", id, null, Map.of("status", String.valueOf(status)));
    }
}
