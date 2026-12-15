package com.campusflow.finance;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/finance")
public class FinanceController {
    private final FinanceService service;

    public FinanceController(FinanceService service) { this.service = service; }

    @GetMapping("/masters")
    public Map<String, Object> masters() { return service.masters(); }

    public record CategoryReq(String code, String name) {}
    @PostMapping("/categories")
    public Map<String, Object> category(@RequestBody CategoryReq r) { return Map.of("id", service.saveCategory(r.code(), r.name())); }

    public record VendorReq(String name, String gstin, String phone, String email, String serviceType) {}
    @PostMapping("/vendors")
    public Map<String, Object> vendor(@RequestBody VendorReq r) { return Map.of("id", service.saveVendor(r.name(), r.gstin(), r.phone(), r.email(), r.serviceType())); }

    @GetMapping("/expenses")
    public List<Map<String, Object>> expenses(@RequestParam(required = false) String status,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                              @RequestParam(required = false) UUID categoryId) {
        return service.expenses(status, from, to, categoryId);
    }

    @PostMapping("/expenses")
    public Map<String, Object> create(@RequestBody FinanceService.ExpenseInput in) { return service.createExpense(in); }

    public record Decision(boolean approve, String note) {}
    @PostMapping("/expenses/{id}/decision")
    public void decide(@PathVariable UUID id, @RequestBody Decision d) { service.decideExpense(id, d.approve(), d.note()); }

    @PostMapping("/expenses/{id}/paid")
    public void paid(@PathVariable UUID id) { service.markPaid(id); }

    @GetMapping("/budgets")
    public List<Map<String, Object>> budgets() { return service.budgets(); }

    public record BudgetReq(UUID categoryId, UUID departmentId, BigDecimal amount) {}
    @PostMapping("/budgets")
    public Map<String, Object> budget(@RequestBody BudgetReq r) { return Map.of("id", service.saveBudget(r.categoryId(), r.departmentId(), r.amount())); }

    public record IncomeReq(String head, String description, BigDecimal amount, LocalDate date) {}
    @PostMapping("/income")
    public Map<String, Object> income(@RequestBody IncomeReq r) { return Map.of("id", service.addIncome(r.head(), r.description(), r.amount(), r.date())); }

    @GetMapping("/income")
    public List<Map<String, Object>> incomes(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.incomes(from, to);
    }

    @GetMapping("/income-expenditure")
    public Map<String, Object> ie(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.incomeExpenditure(from, to);
    }

    @GetMapping("/cashbook")
    public Map<String, Object> cashbook(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(required = false) String mode) {
        return service.cashbook(from, to, mode);
    }
}
