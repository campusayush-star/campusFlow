package com.campusflow.hrms;

import com.campusflow.common.security.Auth;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/hr")
public class HrController {
    private final EmployeeService employees;
    private final StaffAttendanceService attendance;
    private final LeaveService leave;

    public HrController(EmployeeService employees, StaffAttendanceService attendance, LeaveService leave) {
        this.employees = employees;
        this.attendance = attendance;
        this.leave = leave;
    }

    @GetMapping("/employees")
    public List<Map<String, Object>> directory(@RequestParam(required = false) String q, @RequestParam(required = false) UUID departmentId,
                                               @RequestParam(required = false) String category) {
        return employees.directory(q, departmentId, category);
    }

    @GetMapping("/employees/{id}")
    public Map<String, Object> employee(@PathVariable UUID id) { return employees.get(id); }

    @GetMapping("/me")
    public Map<String, Object> me() {
        if (Auth.user().employeeId() == null) throw com.campusflow.common.web.ApiException.notFound("Employee record for this account");
        return employees.get(Auth.user().employeeId());
    }

    @PostMapping("/employees")
    public Map<String, Object> create(@Valid @RequestBody EmployeeService.EmployeeInput in) { return employees.create(in); }

    @PostMapping("/employees/{id}/shift")
    public Map<String, Object> shift(@PathVariable UUID id, @RequestBody Map<String, String> b) {
        employees.assignShift(id, UUID.fromString(b.get("shiftId")), LocalDate.parse(b.getOrDefault("from", LocalDate.now().toString())));
        return Map.of("ok", true);
    }

    @PostMapping("/employees/{id}/salary")
    public Map<String, Object> salary(@PathVariable UUID id, @RequestBody Map<String, String> b) {
        employees.setSalary(id, new BigDecimal(b.get("monthlyBasic")), new BigDecimal(b.getOrDefault("overtimeHourlyRate", "0")),
                LocalDate.parse(b.getOrDefault("effectiveFrom", LocalDate.now().withDayOfMonth(1).toString())), null);
        return Map.of("ok", true);
    }

    @GetMapping("/reference")
    public Map<String, Object> reference() { return employees.reference(); }

    @GetMapping("/recruitment")
    public Map<String, Object> recruitment() { return employees.recruitment(); }

    @PostMapping("/recruitment/applicants/{id}/stage")
    public Map<String, Object> stage(@PathVariable UUID id, @RequestBody Map<String, String> b) {
        employees.moveApplicant(id, b.get("stage"));
        return Map.of("ok", true);
    }

    // ---- staff attendance
    @PostMapping("/attendance/check-in")
    public Map<String, Object> checkIn(@RequestBody StaffAttendanceService.CheckIn in) { return attendance.checkIn(in); }

    @PostMapping("/attendance/check-out")
    public Map<String, Object> checkOut(@RequestBody(required = false) Map<String, Integer> b) {
        return attendance.checkOut(b == null ? null : b.get("breakMinutes"));
    }

    @GetMapping("/attendance/me")
    public Map<String, Object> myAttendance(@RequestParam(required = false) String month) {
        return attendance.my(month == null ? YearMonth.now() : YearMonth.parse(month));
    }

    @GetMapping("/attendance/register")
    public Map<String, Object> register(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return attendance.register(date == null ? LocalDate.now() : date);
    }

    @PostMapping("/attendance/{recordId}/decision")
    public Map<String, Object> manualDecision(@PathVariable UUID recordId, @RequestBody Map<String, Boolean> b) {
        attendance.approveManual(recordId, Boolean.TRUE.equals(b.get("approve")));
        return Map.of("ok", true);
    }

    @PostMapping("/attendance/qr")
    public Map<String, Object> qr(@RequestBody Map<String, String> b) { return attendance.issueQr(UUID.fromString(b.get("campusId"))); }

    @GetMapping("/geofences")
    public List<Map<String, Object>> geofences() { return attendance.geofences(); }

    @PostMapping("/geofences")
    public Map<String, Object> geofence(@RequestBody Map<String, String> b) {
        return Map.of("id", attendance.saveGeofence(UUID.fromString(b.get("campusId")), b.get("name"), new BigDecimal(b.get("latitude")),
                new BigDecimal(b.get("longitude")), Integer.parseInt(b.get("radius"))));
    }

    @GetMapping("/attendance/exceptions")
    public List<Map<String, Object>> exceptions() {
        Auth.require("staff_attendance.manage");
        return attendance.missingCheckIns(LocalDate.now(), 30);
    }

    // ---- leave
    @GetMapping("/leave/types")
    public List<Map<String, Object>> types() { return leave.types(); }

    @GetMapping("/leave/me")
    public Map<String, Object> myLeave() { return leave.mine(); }

    @PostMapping("/leave")
    public Map<String, Object> apply(@RequestBody LeaveService.LeaveInput in) { return leave.apply(in); }

    @PostMapping("/leave/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable UUID id) { leave.cancel(id); return Map.of("ok", true); }

    @GetMapping("/leave/approvals")
    public List<Map<String, Object>> approvals() { return leave.approvals(); }

    @GetMapping("/leave/all")
    public List<Map<String, Object>> all(@RequestParam(required = false) String status) {
        Auth.require("leave.approve");
        return leave.requests(null, status);
    }

    @PostMapping("/leave/{id}/decision")
    public Map<String, Object> decide(@PathVariable UUID id, @RequestBody Map<String, Object> b) {
        leave.decide(id, Boolean.TRUE.equals(b.get("approve")), (String) b.get("note"));
        return Map.of("ok", true);
    }

    @GetMapping("/leave/calendar")
    public List<Map<String, Object>> calendar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return leave.calendar(from, to);
    }
}
