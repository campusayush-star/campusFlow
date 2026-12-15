package com.campusflow.fees;

import com.campusflow.audit.AuditService;
import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Counters;
import com.campusflow.common.util.Json;
import com.campusflow.common.web.ApiException;
import com.campusflow.student.StudentAccess;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Payment workflow: itemised outstanding → order (5-minute expiry by default)
 * → UPI QR / checkout → server-side verification (webhook or checkout
 * signature) → idempotent settlement → append-only ledger → official receipt
 * → notification. The ledger is never updated from a browser response.
 */
@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final PaymentGateway gateway;
    private final CampusFlowProperties props;
    private final TransactionTemplate tx;
    private final Counters counters;
    private final FeeService fees;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final Json json;

    public PaymentService(JdbcClient jdbc, StudentAccess access, PaymentGateway gateway, CampusFlowProperties props, TransactionTemplate tx,
                          Counters counters, FeeService fees, ApplicationEventPublisher events, AuditService audit, Json json) {
        this.jdbc = jdbc;
        this.access = access;
        this.gateway = gateway;
        this.props = props;
        this.tx = tx;
        this.counters = counters;
        this.fees = fees;
        this.events = events;
        this.audit = audit;
        this.json = json;
    }

    public record Allocation(UUID studentFeeId, BigDecimal amount) {}

    /** Creates an order for selected fee lines (or all outstanding lines). Amounts are always computed server-side. */
    public Map<String, Object> createOrder(UUID studentId, List<UUID> lineIds, String methodHint) {
        access.assertAccess("payment.initiate", studentId);
        return tx.execute(s -> {
            UUID inst = TenantContext.requireInstitutionId();
            Long open = jdbc.sql("SELECT count(*) FROM payment_order WHERE student_id = ? AND status IN ('CREATED','PENDING') AND expires_at > now()")
                    .param(studentId).query(Long.class).single();
            if (open > 0) {
                jdbc.sql("UPDATE payment_order SET status = 'EXPIRED', failure_reason = 'Superseded by a new payment request' WHERE student_id = ? AND status IN ('CREATED','PENDING')")
                        .param(studentId).update();
            }
            var lines = jdbc.sql("SELECT id, description, " + FeeService.OUTSTANDING + " AS outstanding FROM student_fee sf WHERE sf.student_id = ? AND sf.status IN ('DUE','PARTIAL') ORDER BY sf.due_date")
                    .param(studentId).query().listOfRows();
            List<Allocation> allocations = new ArrayList<>();
            List<Map<String, Object>> items = new ArrayList<>();
            for (var l : lines) {
                if (lineIds != null && !lineIds.isEmpty() && !lineIds.contains((UUID) l.get("id"))) continue;
                BigDecimal out = (BigDecimal) l.get("outstanding");
                if (out.signum() <= 0) continue;
                allocations.add(new Allocation((UUID) l.get("id"), out));
                items.add(Map.of("description", l.get("description"), "amount", out));
            }
            if (allocations.isEmpty()) throw ApiException.badRequest("There is nothing outstanding to pay");
            BigDecimal total = allocations.stream().map(Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            String ref = refPrefix() + LocalDate.now().getYear() % 100 + String.format("%08d", counters.next(inst, "PAYMENT_ORDER"));
            String providerOrderId = gateway.createOrder(ref, total, "INR");
            int expiryMinutes = jdbc.sql("SELECT coalesce((settings->'payments'->>'orderExpiryMinutes')::int, ?) FROM institution")
                    .param((int) props.payments().orderExpiry().toMinutes()).query(Integer.class).single();
            OffsetDateTime expires = OffsetDateTime.now().plusMinutes(expiryMinutes);
            String upi = "upi://pay?pa=" + enc(props.payments().upiVpa()) + "&pn=" + enc(props.payments().upiPayeeName()) + "&am=" + total.setScale(2, RoundingMode.HALF_UP)
                    + "&cu=INR&tr=" + ref + "&tn=" + enc("Fee " + ref);
            UUID id = jdbc.sql("""
                    INSERT INTO payment_order (institution_id, student_id, order_ref, provider, provider_order_id, amount, method_hint, status, allocations, upi_payload, expires_at, created_by)
                    VALUES (?,?,?,?,?,?,?,'CREATED',?,?,?,?) RETURNING id""")
                    .params(inst, studentId, ref, gateway.provider(), providerOrderId, total, methodHint, json.jsonb(allocations), upi, expires, Auth.user().userId())
                    .query(UUID.class).single();
            audit.record("PAYMENT_ORDER_CREATED", "payment_order", id, null, Map.of("amount", total, "ref", ref, "provider", gateway.provider()));
            Map<String, Object> out = new LinkedHashMap<>(order(id));
            out.put("items", items);
            return out;
        });
    }

    /** Order references are globally unique (gateways see them), so they carry the institution code. */
    private String refPrefix() {
        return jdbc.sql("SELECT code FROM institution").query(String.class).single().replaceAll("[^A-Za-z0-9]", "").toUpperCase() + "-";
    }

    public Map<String, Object> order(UUID orderId) {
        var o = jdbc.sql("""
                SELECT id, student_id AS "studentId", order_ref AS "orderRef", provider, provider_order_id AS "providerOrderId", amount, currency, status,
                       method_hint AS "methodHint", upi_payload AS "upiPayload", expires_at AS "expiresAt", created_at AS "createdAt", paid_at AS "paidAt",
                       failure_reason AS "failureReason", allocations::text AS allocations,
                       (SELECT r.id FROM receipt r JOIN payment_transaction t ON t.id = r.payment_transaction_id WHERE t.payment_order_id = payment_order.id LIMIT 1) AS "receiptId"
                FROM payment_order WHERE id = ?""").param(orderId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Payment order"));
        access.assertAccess("fees.read", (UUID) o.get("studentId"));
        Map<String, Object> out = new LinkedHashMap<>(o);
        if (("CREATED".equals(o.get("status")) || "PENDING".equals(o.get("status"))) && com.campusflow.common.util.Times.odt(o.get("expiresAt")).isBefore(OffsetDateTime.now())) {
            out.put("status", "EXPIRED");
        }
        out.put("qrDataUrl", qr((String) o.get("upiPayload")));
        out.put("gatewayKey", gateway.publicKey());
        out.put("sandbox", "SANDBOX".equals(o.get("provider")));
        return out;
    }

    // --------------------------------------------------------------- verification
    /** Entry point for provider webhooks. Signature is checked before anything is parsed or trusted. */
    public Map<String, Object> handleWebhook(String provider, String body, String signature, String eventIdHeader) {
        boolean valid = gateway.provider().equalsIgnoreCase(provider) && gateway.verifyWebhook(body, signature);
        JsonNode root;
        try { root = json.tree(body); } catch (RuntimeException e) { throw ApiException.badRequest("Malformed payload"); }
        String eventId = eventIdHeader != null ? eventIdHeader : root.path("id").asString("evt_" + UUID.randomUUID());
        return TenantContext.asSystem(() -> tx.execute(s -> {
            int fresh = jdbc.sql("""
                    INSERT INTO payment_webhook_event (provider, event_id, event_type, signature_valid, payload) VALUES (?,?,?,?,?::jsonb)
                    ON CONFLICT (provider, event_id) DO NOTHING""")
                    .params(provider.toUpperCase(), eventId, root.path("event").asString(null), valid, body).update();
            if (fresh == 0) return Map.<String, Object>of("status", "duplicate");
            if (!valid) {
                log.warn("Rejected payment webhook with invalid signature (provider={}, event={})", provider, eventId);
                throw ApiException.forbidden("Invalid signature");
            }
            String event = root.path("event").asString("");
            JsonNode payment = root.path("payload").path("payment").path("entity");
            String providerOrderId = payment.path("order_id").asString(null);
            String paymentId = payment.path("id").asString(null);
            BigDecimal amount = BigDecimal.valueOf(payment.path("amount").asLong(0)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            String method = payment.path("method").asString("upi");
            String result = switch (event) {
                case "payment.captured", "order.paid" -> settle(providerOrderId, paymentId, amount, method, "WEBHOOK", body);
                case "payment.failed" -> fail(providerOrderId, payment.path("error_description").asString("Payment failed"));
                default -> "ignored";
            };
            jdbc.sql("UPDATE payment_webhook_event SET processed_at = now(), processing_result = ? WHERE provider = ? AND event_id = ?")
                    .params(result, provider.toUpperCase(), eventId).update();
            return Map.<String, Object>of("status", result);
        }));
    }

    /** Checkout callback (Razorpay Checkout returns order_id, payment_id and an HMAC signature). */
    public Map<String, Object> verifyCheckout(UUID orderId, String paymentId, String signature, BigDecimal amount, String method) {
        var o = order(orderId);
        if (!gateway.verifyCheckout((String) o.get("providerOrderId"), paymentId, signature)) throw ApiException.forbidden("Signature verification failed");
        String r = TenantContext.asSystem(() -> tx.execute(s -> settle((String) o.get("providerOrderId"), paymentId,
                amount == null ? (BigDecimal) o.get("amount") : amount, method == null ? "upi" : method, "CHECKOUT_SIGNATURE", null)));
        return Map.of("status", r);
    }

    /**
     * Idempotent settlement. Locks the order, refuses amount mismatches, writes
     * the transaction (unique provider payment id prevents double posting),
     * allocates to fee lines, posts PAYMENT ledger credits and issues a receipt.
     */
    String settle(String providerOrderId, String paymentId, BigDecimal amount, String method, String via, String raw) {
        var o = jdbc.sql("SELECT id, institution_id, student_id, amount, status, allocations::text AS allocations, expires_at FROM payment_order WHERE provider_order_id = ? FOR UPDATE")
                .param(providerOrderId).query().listOfRows().stream().findFirst().orElse(null);
        if (o == null) return "unknown-order";
        if ("PAID".equals(o.get("status"))) return "already-paid";
        UUID orderId = (UUID) o.get("id");
        UUID inst = (UUID) o.get("institution_id");
        UUID studentId = (UUID) o.get("student_id");
        if (amount.compareTo((BigDecimal) o.get("amount")) != 0) {
            jdbc.sql("UPDATE payment_order SET status = 'FAILED', failure_reason = ? WHERE id = ?")
                    .params("Amount mismatch: received " + amount + ", expected " + o.get("amount") + " – held for reconciliation", orderId).update();
            return "amount-mismatch";
        }
        Integer dup = jdbc.sql("SELECT count(*) FROM payment_transaction WHERE provider_payment_id = ?").param(paymentId).query(Integer.class).single();
        if (dup > 0) return "duplicate-payment";
        UUID txId = jdbc.sql("""
                INSERT INTO payment_transaction (institution_id, payment_order_id, provider_payment_id, amount, method, status, verified_via, raw_payload)
                VALUES (?,?,?,?,?,'CAPTURED',?,?::jsonb) RETURNING id""")
                .params(inst, orderId, paymentId, amount, method, via, raw).query(UUID.class).single();
        List<Allocation> allocations = json.read((String) o.get("allocations"), new tools.jackson.core.type.TypeReference<List<Allocation>>() {});
        List<Map<String, Object>> receiptItems = new ArrayList<>();
        BigDecimal remaining = amount;
        for (Allocation a : allocations) {
            var line = jdbc.sql("SELECT description, " + FeeService.OUTSTANDING + " AS outstanding FROM student_fee sf WHERE sf.id = ? FOR UPDATE")
                    .param(a.studentFeeId()).query().singleRow();
            BigDecimal apply = remaining.min(a.amount()).min(((BigDecimal) line.get("outstanding")).max(BigDecimal.ZERO));
            if (apply.signum() <= 0) continue;
            jdbc.sql("UPDATE student_fee SET paid_amount = paid_amount + ? WHERE id = ?").params(apply, a.studentFeeId()).update();
            jdbc.sql("""
                    INSERT INTO fee_ledger_entry (institution_id, student_id, student_fee_id, entry_type, debit, credit, narration, reference)
                    VALUES (?,?,?,'PAYMENT',0,?,?,?)""")
                    .params(inst, studentId, a.studentFeeId(), apply, "Payment received (" + method + ")", paymentId).update();
            fees.refreshStatus(a.studentFeeId());
            receiptItems.add(Map.of("description", line.get("description"), "amount", apply));
            remaining = remaining.subtract(apply);
        }
        if (remaining.signum() > 0) {
            jdbc.sql("""
                    INSERT INTO fee_ledger_entry (institution_id, student_id, entry_type, debit, credit, narration, reference)
                    VALUES (?,?,'ADJUSTMENT',0,?,?,?)""").params(inst, studentId, remaining, "Advance / unallocated credit", paymentId).update();
            receiptItems.add(Map.of("description", "Advance credit", "amount", remaining));
        }
        boolean late = com.campusflow.common.util.Times.odt(o.get("expires_at")).isBefore(OffsetDateTime.now());
        jdbc.sql("UPDATE payment_order SET status = 'PAID', paid_at = now(), failure_reason = ? WHERE id = ?")
                .params(late ? "Captured after the request expired – accepted and flagged for review" : null, orderId).update();
        String year = jdbc.sql("SELECT name FROM academic_year WHERE institution_id = ? AND is_current").param(inst).query(String.class).optional().orElse(String.valueOf(LocalDate.now().getYear()));
        String receiptNo = "RCPT/" + year + "/" + String.format("%06d", counters.next(inst, "RECEIPT_" + year));
        UUID receiptId = jdbc.sql("""
                INSERT INTO receipt (institution_id, receipt_no, payment_transaction_id, student_id, amount, payment_method, items)
                VALUES (?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, receiptNo, txId, studentId, amount, method.toUpperCase(), json.jsonb(receiptItems)).query(UUID.class).single();
        jdbc.sql("""
                INSERT INTO audit_log (institution_id, actor_email, action, entity_type, entity_id, after_state)
                VALUES (?, 'payment-gateway', 'PAYMENT_SETTLED', 'payment_order', ?, ?)""")
                .params(inst, orderId.toString(), json.jsonb(Map.of("receiptNo", receiptNo, "amount", amount, "via", via))).update();
        events.publishEvent(new DomainEvents.PaymentSucceeded(inst, orderId, studentId, receiptId, receiptNo, amount));
        return "settled";
    }

    String fail(String providerOrderId, String reason) {
        var o = jdbc.sql("SELECT id, institution_id, student_id, status FROM payment_order WHERE provider_order_id = ? FOR UPDATE")
                .param(providerOrderId).query().listOfRows().stream().findFirst().orElse(null);
        if (o == null) return "unknown-order";
        if ("PAID".equals(o.get("status"))) return "already-paid";
        jdbc.sql("UPDATE payment_order SET status = 'FAILED', failure_reason = ? WHERE id = ?").params(reason, o.get("id")).update();
        events.publishEvent(new DomainEvents.PaymentFailed((UUID) o.get("institution_id"), (UUID) o.get("id"), (UUID) o.get("student_id"), reason));
        return "failed";
    }

    /**
     * Sandbox only: builds a provider-shaped webhook, signs it with the
     * sandbox secret and sends it through {@link #handleWebhook}. No money
     * moves; the UI labels this clearly as a sandbox simulation.
     */
    public Map<String, Object> simulateSandbox(UUID orderId, boolean success, String method) {
        if (!(gateway instanceof PaymentGateways.Sandbox sandbox)) throw ApiException.forbidden("Sandbox simulation is disabled when a live gateway is configured");
        var o = order(orderId);
        if ("EXPIRED".equals(o.get("status"))) throw ApiException.conflict("This payment request has expired. Create a new one.");
        long paise = ((BigDecimal) o.get("amount")).multiply(BigDecimal.valueOf(100)).longValue();
        String paymentId = "sbx_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String body = json.write(Map.of(
                "id", "evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16),
                "event", success ? "payment.captured" : "payment.failed",
                "payload", Map.of("payment", Map.of("entity", Map.of(
                        "id", paymentId, "order_id", o.get("providerOrderId"), "amount", paise, "currency", "INR",
                        "method", method == null ? "upi" : method, "status", success ? "captured" : "failed",
                        "error_description", success ? "" : "Sandbox: payment declined by the simulated bank")))));
        return handleWebhook("SANDBOX", body, sandbox.sign(body), null);
    }

    /** Counter collection by finance staff (cash/cheque/DD). Same settlement path, verified_via COUNTER. */
    public Map<String, Object> recordCounterPayment(UUID studentId, BigDecimal amount, String mode, String reference) {
        Auth.require("fees.collect");
        access.assertAccess("fees.read", studentId);
        if (amount == null || amount.signum() <= 0) throw ApiException.badRequest("Amount must be positive");
        return tx.execute(s -> {
            UUID inst = TenantContext.requireInstitutionId();
            var lines = jdbc.sql("SELECT id, " + FeeService.OUTSTANDING + " AS outstanding FROM student_fee sf WHERE sf.student_id = ? AND sf.status IN ('DUE','PARTIAL') ORDER BY sf.due_date")
                    .param(studentId).query().listOfRows();
            List<Allocation> alloc = new ArrayList<>();
            BigDecimal left = amount;
            for (var l : lines) {
                if (left.signum() <= 0) break;
                BigDecimal a = left.min((BigDecimal) l.get("outstanding"));
                alloc.add(new Allocation((UUID) l.get("id"), a));
                left = left.subtract(a);
            }
            String ref = refPrefix() + "CTR" + String.format("%08d", counters.next(inst, "PAYMENT_ORDER"));
            String providerOrderId = "counter_" + UUID.randomUUID();
            jdbc.sql("""
                    INSERT INTO payment_order (institution_id, student_id, order_ref, provider, provider_order_id, amount, method_hint, status, allocations, expires_at, created_by)
                    VALUES (?,?,?,'SANDBOX',?,?,?,'PENDING',?,now() + interval '1 hour',?)""")
                    .params(inst, studentId, ref, providerOrderId, amount, mode, json.jsonb(alloc), Auth.user().userId()).update();
            String r = settle(providerOrderId, "counter_" + mode.toLowerCase() + "_" + (reference == null ? UUID.randomUUID() : reference), amount, mode, "COUNTER", null);
            return Map.<String, Object>of("status", r, "orderRef", ref);
        });
    }

    public Map<String, Object> receipt(UUID receiptId) {
        var r = jdbc.sql("""
                SELECT r.id, r.receipt_no AS "receiptNo", r.amount, r.payment_method AS method, r.items::text AS items, r.issued_at AS "issuedAt", r.student_id AS "studentId",
                       s.first_name || ' ' || s.last_name AS student, s.admission_no AS "admissionNo", cg.name || ' ' || sec.name AS "className",
                       t.provider_payment_id AS "transactionId", t.verified_via AS "verifiedVia", o.order_ref AS "orderRef", o.provider,
                       i.name AS institution, i.address AS "institutionAddress", i.city, i.phone AS "institutionPhone", i.brand_color AS "brandColor"
                FROM receipt r JOIN student s ON s.id = r.student_id JOIN institution i ON i.id = r.institution_id
                LEFT JOIN payment_transaction t ON t.id = r.payment_transaction_id LEFT JOIN payment_order o ON o.id = t.payment_order_id
                LEFT JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE' LEFT JOIN section sec ON sec.id = en.section_id
                LEFT JOIN class_group cg ON cg.id = sec.class_group_id WHERE r.id = ?""").param(receiptId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Receipt"));
        access.assertAccess("fees.read", (UUID) r.get("studentId"));
        return r;
    }

    /** Marks unpaid requests past their expiry as EXPIRED (every 30 s). */
    @Scheduled(fixedDelay = 30000, initialDelay = 15000)
    public void expireOrders() {
        TenantContext.asSystem(() -> jdbc.sql("UPDATE payment_order SET status = 'EXPIRED' WHERE status IN ('CREATED','PENDING') AND expires_at < now()").update());
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

    static String qr(String payload) {
        if (payload == null) return null;
        try {
            var matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 240, 240,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 1));
            BufferedImage img = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < matrix.getWidth(); x++) for (int y = 0; y < matrix.getHeight(); y++) img.setRGB(x, y, matrix.get(x, y) ? 0x1D2B40 : 0xFFFFFF);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            return null;
        }
    }
}
