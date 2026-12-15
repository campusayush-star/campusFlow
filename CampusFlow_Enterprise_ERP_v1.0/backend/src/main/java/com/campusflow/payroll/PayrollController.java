package com.campusflow.payroll;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payroll")
public class PayrollController {
    private final PayrollService service;

    public PayrollController(PayrollService service) { this.service = service; }

    @GetMapping("/runs")
    public List<Map<String, Object>> runs() { return service.runs(); }

    @PostMapping("/runs")
    public Map<String, Object> create(@RequestBody Map<String, Integer> b) { return Map.of("id", service.createRun(b.get("year"), b.get("month"))); }

    @GetMapping("/runs/{id}")
    public Map<String, Object> run(@PathVariable UUID id) { return service.runDetail(id); }

    @PostMapping("/runs/{id}/calculate")
    public Map<String, Object> calculate(@PathVariable UUID id) { return service.calculate(id); }

    @PostMapping("/runs/{id}/submit")
    public Map<String, Object> submit(@PathVariable UUID id) { service.submit(id); return Map.of("ok", true); }

    @PostMapping("/runs/{id}/approve")
    public Map<String, Object> approve(@PathVariable UUID id) { service.approve(id); return Map.of("ok", true); }

    @PostMapping("/runs/{id}/return")
    public Map<String, Object> returnRun(@PathVariable UUID id, @RequestBody(required = false) Map<String, String> b) {
        service.reject(id, b == null ? null : b.get("note"));
        return Map.of("ok", true);
    }

    @PostMapping("/runs/{id}/lock")
    public Map<String, Object> lock(@PathVariable UUID id) { service.lock(id); return Map.of("ok", true); }

    @PostMapping("/runs/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable UUID id) { service.cancel(id); return Map.of("ok", true); }

    @GetMapping(value = "/runs/{id}/bank-export", produces = "text/csv")
    public ResponseEntity<String> bank(@PathVariable UUID id) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=payroll-" + id + ".csv")
                .contentType(MediaType.parseMediaType("text/csv")).body(service.bankExport(id));
    }

    @GetMapping("/payslips/me")
    public List<Map<String, Object>> mine() { return service.myPayslips(); }

    @GetMapping("/payslips/{id}")
    public Map<String, Object> payslip(@PathVariable UUID id) { return service.payslip(id); }

    @GetMapping("/reimbursements")
    public List<Map<String, Object>> claims(@RequestParam(defaultValue = "true") boolean mine) { return service.claims(mine); }

    @PostMapping("/reimbursements")
    public Map<String, Object> claim(@RequestBody Map<String, String> b) {
        return Map.of("id", service.claim(b.get("category"), b.get("description"), new BigDecimal(b.get("amount")), LocalDate.parse(b.get("date"))));
    }

    @PostMapping("/reimbursements/{id}/decision")
    public Map<String, Object> decide(@PathVariable UUID id, @RequestBody Map<String, Boolean> b) {
        service.decideClaim(id, Boolean.TRUE.equals(b.get("approve")));
        return Map.of("ok", true);
    }
}
