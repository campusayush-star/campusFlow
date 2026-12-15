package com.campusflow.operations;

import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/operations")
public class OperationsController {
    private final OperationsService service;

    public OperationsController(OperationsService service) { this.service = service; }

    @GetMapping("/hostels")
    public Map<String, Object> hostels() { return service.hostels(); }

    @GetMapping("/hostel-allocations")
    public List<Map<String, Object>> hostelAllocations(@RequestParam(required = false) UUID hostelId) { return service.hostelAllocations(hostelId); }

    public record BedReq(UUID roomId, UUID studentId, String bed, String mealPlan) {}
    @PostMapping("/hostel-allocations")
    public Map<String, Object> allocate(@RequestBody BedReq r) { return Map.of("id", service.allocateBed(r.roomId(), r.studentId(), r.bed(), r.mealPlan())); }

    @PostMapping("/hostel-allocations/{id}/vacate")
    public void vacate(@PathVariable UUID id) { service.vacate(id); }

    @GetMapping("/transport")
    public Map<String, Object> transport() { return service.transport(); }

    @GetMapping("/transport-allocations")
    public List<Map<String, Object>> transportAllocations(@RequestParam(required = false) UUID routeId) { return service.transportAllocations(routeId); }

    public record TransportReq(UUID studentId, UUID routeId, UUID stopId) {}
    @PostMapping("/transport-allocations")
    public Map<String, Object> allocateTransport(@RequestBody TransportReq r) { return Map.of("id", service.allocateTransport(r.studentId(), r.routeId(), r.stopId())); }

    public record StopReq(String name, int sequence, LocalTime pickupTime, LocalTime dropTime) {}
    @PostMapping("/routes/{id}/stops")
    public Map<String, Object> stop(@PathVariable UUID id, @RequestBody StopReq r) { return Map.of("id", service.addStop(id, r.name(), r.sequence(), r.pickupTime(), r.dropTime())); }

    public record VehicleLogReq(String type, LocalDate date, BigDecimal amount, Integer odometerKm, String notes) {}
    @PostMapping("/vehicles/{id}/logs")
    public Map<String, Object> vehicleLog(@PathVariable UUID id, @RequestBody VehicleLogReq r) {
        return Map.of("id", service.vehicleLog(id, r.type(), r.date(), r.amount(), r.odometerKm(), r.notes()));
    }

    @GetMapping("/library/books")
    public List<Map<String, Object>> books(@RequestParam(required = false) String q) { return service.books(q); }

    public record BookReq(String isbn, String title, String author, String category, int copies, boolean digital) {}
    @PostMapping("/library/books")
    public Map<String, Object> addBook(@RequestBody BookReq r) { return Map.of("id", service.addBook(r.isbn(), r.title(), r.author(), r.category(), r.copies(), r.digital())); }

    @GetMapping("/library/issues")
    public List<Map<String, Object>> issues(@RequestParam(defaultValue = "false") boolean openOnly) { return service.issues(openOnly); }

    public record IssueReq(UUID bookId, UUID studentId, UUID employeeId, Integer days) {}
    @PostMapping("/library/issues")
    public Map<String, Object> issue(@RequestBody IssueReq r) {
        return Map.of("id", service.issueBook(r.bookId(), r.studentId(), r.employeeId(), r.days() == null ? 14 : r.days()));
    }

    @PostMapping("/library/issues/{id}/return")
    public Map<String, Object> returnBook(@PathVariable UUID id) { return service.returnBook(id); }

    @PostMapping("/library/issues/{id}/renew")
    public void renew(@PathVariable UUID id) { service.renew(id); }

    @GetMapping("/activities")
    public List<Map<String, Object>> activities() { return service.activities(); }

    public record ParticipantReq(UUID studentId, String achievement) {}
    @PostMapping("/activities/{id}/participants")
    public void participant(@PathVariable UUID id, @RequestBody ParticipantReq r) { service.addParticipant(id, r.studentId(), r.achievement()); }

    @GetMapping("/facilities")
    public Map<String, Object> facilities() { return service.facilities(); }

    public record MaintenanceReq(String title, String location, String priority, UUID assetId) {}
    @PostMapping("/maintenance")
    public Map<String, Object> maintenance(@RequestBody MaintenanceReq r) { return Map.of("id", service.reportMaintenance(r.title(), r.location(), r.priority(), r.assetId())); }

    public record StatusReq(String status) {}
    @PostMapping("/maintenance/{id}/status")
    public void maintenanceStatus(@PathVariable UUID id, @RequestBody StatusReq r) { service.maintenanceStatus(id, r.status()); }

    @GetMapping("/cases")
    public List<Map<String, Object>> cases() { return service.cases(); }

    public record CaseReq(UUID studentId, String category, String subject, String details) {}
    @PostMapping("/cases")
    public Map<String, Object> raise(@RequestBody CaseReq r) { return Map.of("id", service.raiseCase(r.studentId(), r.category(), r.subject(), r.details())); }

    public record CaseUpdate(String status, UUID assignTo) {}
    @PostMapping("/cases/{id}")
    public void updateCase(@PathVariable UUID id, @RequestBody CaseUpdate r) { service.updateCase(id, r.status(), r.assignTo()); }
}
