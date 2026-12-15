package com.campusflow.fees;

import com.campusflow.common.security.Auth;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class FeeController {
    private final FeeService fees;
    private final PaymentService payments;

    public FeeController(FeeService fees, PaymentService payments) {
        this.fees = fees;
        this.payments = payments;
    }

    @GetMapping("/fees/students/{studentId}")
    public Map<String, Object> account(@PathVariable UUID studentId) { return fees.account(studentId); }

    @GetMapping("/fees/configuration")
    public Map<String, Object> configuration() { return fees.configuration(); }

    @PostMapping("/fees/fine-policies")
    public Map<String, Object> finePolicy(@RequestBody FeeService.FinePolicyInput in) { return Map.of("id", fees.saveFinePolicy(in)); }

    @PostMapping("/fees/structures")
    public Map<String, Object> structure(@RequestBody FeeService.StructureInput in) { return Map.of("id", fees.saveStructure(in)); }

    @PostMapping("/fees/allocate")
    public Map<String, Object> allocate() { return Map.of("linesCreated", fees.allocateAll()); }

    @PostMapping("/fees/late-fines/run")
    public Map<String, Object> runFines() {
        Auth.require("fees.configure");
        return Map.of("posted", fees.applyLateFines(LocalDate.now()));
    }

    @PostMapping("/fees/lines/{id}/waive-fine")
    public Map<String, Object> waive(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        fees.waiveFine(id, new BigDecimal(body.get("amount")), body.get("reason"));
        return Map.of("ok", true);
    }

    @GetMapping("/fees/concessions")
    public List<Map<String, Object>> concessions() { return fees.concessions(); }

    @PostMapping("/fees/concessions")
    public Map<String, Object> requestConcession(@RequestBody Map<String, String> b) {
        return Map.of("id", fees.requestConcession(UUID.fromString(b.get("studentId")), b.get("feeCategoryId") == null ? null : UUID.fromString(b.get("feeCategoryId")),
                b.getOrDefault("type", "CONCESSION"), new BigDecimal(b.get("percent")), b.get("reason")));
    }

    @PostMapping("/fees/concessions/{id}/decision")
    public Map<String, Object> decide(@PathVariable UUID id, @RequestBody Map<String, Boolean> body) {
        fees.decideConcession(id, Boolean.TRUE.equals(body.get("approve")));
        return Map.of("ok", true);
    }

    @GetMapping("/fees/defaulters")
    public List<Map<String, Object>> defaulters(@RequestParam(defaultValue = "1") int minDaysOverdue) { return fees.defaulters(minDaysOverdue); }

    @GetMapping("/fees/summary")
    public Map<String, Object> summary() { return fees.collectionSummary(); }

    // ----------------------------------------------------------------- payments
    public record OrderRequest(UUID studentId, List<UUID> lineIds, String method) {}

    @PostMapping("/payments/orders")
    public Map<String, Object> createOrder(@RequestBody OrderRequest r) { return payments.createOrder(r.studentId(), r.lineIds(), r.method()); }

    @GetMapping("/payments/orders/{id}")
    public Map<String, Object> order(@PathVariable UUID id) { return payments.order(id); }

    @PostMapping("/payments/orders/{id}/verify")
    public Map<String, Object> verify(@PathVariable UUID id, @RequestBody Map<String, String> b) {
        return payments.verifyCheckout(id, b.get("paymentId"), b.get("signature"), null, b.get("method"));
    }

    @PostMapping("/payments/orders/{id}/sandbox-simulate")
    public Map<String, Object> simulate(@PathVariable UUID id, @RequestBody Map<String, String> b) {
        return payments.simulateSandbox(id, !"FAILURE".equals(b.get("outcome")), b.get("method"));
    }

    @PostMapping("/payments/counter")
    public Map<String, Object> counter(@RequestBody Map<String, String> b) {
        return payments.recordCounterPayment(UUID.fromString(b.get("studentId")), new BigDecimal(b.get("amount")), b.getOrDefault("mode", "CASH"), b.get("reference"));
    }

    @GetMapping("/payments/receipts/{id}")
    public Map<String, Object> receipt(@PathVariable UUID id) { return payments.receipt(id); }

    @PostMapping("/payments/webhooks/{provider}")
    public Map<String, Object> webhook(@PathVariable String provider, @RequestBody String body,
                                       @RequestHeader(name = "X-Razorpay-Signature", required = false) String rzpSig,
                                       @RequestHeader(name = "X-CampusFlow-Signature", required = false) String cfSig,
                                       @RequestHeader(name = "X-Razorpay-Event-Id", required = false) String eventId) {
        return payments.handleWebhook(provider.toUpperCase(), body, rzpSig != null ? rzpSig : cfSig, eventId);
    }
}
