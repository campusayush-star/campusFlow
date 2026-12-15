package com.campusflow.attendance;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/attendance")
public class AttendanceController {
    private final AttendanceService service;

    public AttendanceController(AttendanceService service) { this.service = service; }

    @GetMapping("/roster")
    public Map<String, Object> roster(@RequestParam UUID sectionId, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                      @RequestParam(defaultValue = "0") int periodNo) {
        return service.roster(sectionId, date, periodNo);
    }

    @PostMapping("/sessions")
    public Map<String, Object> submit(@Valid @RequestBody AttendanceService.SubmitInput in) { return service.submit(in); }

    @PostMapping("/records/{id}/correct")
    public Map<String, Object> correct(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        service.correct(id, body.get("status"), body.get("reason"));
        return Map.of("ok", true);
    }

    @GetMapping("/students/{id}")
    public Map<String, Object> student(@PathVariable UUID id, @RequestParam(required = false) String month) {
        return service.studentSummary(id, month == null ? YearMonth.now() : YearMonth.parse(month));
    }

    @GetMapping("/reports/sections")
    public List<Map<String, Object>> sections(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.sectionReport(from, to);
    }

    @GetMapping("/reports/low")
    public List<Map<String, Object>> low(@RequestParam(defaultValue = "75") double threshold) { return service.lowAttendance(threshold); }

    @GetMapping("/my-pending")
    public List<Map<String, Object>> pending(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.pendingForTeacher(date == null ? LocalDate.now() : date);
    }
}
