package com.campusflow.fees;

import com.campusflow.audit.AuditService;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import com.campusflow.student.StudentAccess;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class FeeService {
    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public FeeService(JdbcClient jdbc, StudentAccess access, AuditService audit, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.access = access;
        this.audit = audit;
        this.events = events;
    }

    static final String OUTSTANDING = "(sf.amount - sf.concession_amount + sf.fine_amount - sf.fine_waived - sf.paid_amount)";

    /**
     * Allocates every applicable fee instalment to a student for the year.
     * Applicability: class/programme match, hosteller/day-scholar, transport,
     * optional subscriptions and new-admission fees. Idempotent.
     */
    @Transactional
    public int allocateForStudent(UUID studentId, UUID academicYearId) {
        UUID inst = TenantContext.requireInstitutionId();
        var st = jdbc.sql("""
                SELECT s.is_hosteller, s.uses_transport, s.admission_date, sec.class_group_id, cg.program_id, ay.start_date
                FROM student s JOIN enrolment en ON en.student_id = s.id AND en.academic_year_id = ?
                JOIN section sec ON sec.id = en.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                JOIN academic_year ay ON ay.id = en.academic_year_id WHERE s.id = ?""")
                .params(academicYearId, studentId).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("Student has no enrolment in that academic year"));
        boolean hosteller = (Boolean) st.get("is_hosteller");
        boolean transport = (Boolean) st.get("uses_transport");
        boolean newAdmission = !((java.sql.Date) st.get("admission_date")).toLocalDate().isBefore(((java.sql.Date) st.get("start_date")).toLocalDate());
        var structures = jdbc.sql("""
                SELECT fs.id, fs.name, fs.amount, fs.applicability, fs.fee_category_id FROM fee_structure fs
                WHERE fs.active AND fs.academic_year_id = ?
                  AND (fs.class_group_id IS NULL OR fs.class_group_id = ?) AND (fs.program_id IS NULL OR fs.program_id = ?)""")
                .params(academicYearId, st.get("class_group_id"), st.get("program_id")).query().listOfRows();
        int created = 0;
        for (var fs : structures) {
            String app = (String) fs.get("applicability");
            boolean applies = switch (app) {
                case "ALL" -> true;
                case "HOSTELLER" -> hosteller;
                case "DAY_SCHOLAR" -> !hosteller;
                case "TRANSPORT" -> transport;
                case "NEW_ADMISSION" -> newAdmission;
                case "OPTIONAL" -> jdbc.sql("SELECT count(*) FROM optional_fee_subscription WHERE student_id = ? AND fee_structure_id = ?")
                        .params(studentId, fs.get("id")).query(Long.class).single() > 0;
                default -> false;
            };
            if (!applies) continue;
            BigDecimal concessionPct = jdbc.sql("""
                    SELECT coalesce(max(percent), 0) FROM concession WHERE student_id = ? AND status = 'APPROVED'
                    AND (fee_category_id IS NULL OR fee_category_id = ?)""").params(studentId, fs.get("fee_category_id")).query(BigDecimal.class).single();
            for (var inst2 : jdbc.sql("SELECT id, label, due_date, percent FROM fee_installment WHERE fee_structure_id = ? ORDER BY due_date")
                    .param(fs.get("id")).query().listOfRows()) {
                BigDecimal amount = ((BigDecimal) fs.get("amount")).multiply((BigDecimal) inst2.get("percent")).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal concession = amount.multiply(concessionPct).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                String desc = fs.get("name") + " · " + inst2.get("label");
                UUID lineId = jdbc.sql("""
                        INSERT INTO student_fee (institution_id, student_id, fee_structure_id, fee_installment_id, academic_year_id, description, due_date, amount, concession_amount)
                        VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (student_id, fee_installment_id) DO NOTHING RETURNING id""")
                        .params(inst, studentId, fs.get("id"), inst2.get("id"), academicYearId, desc, inst2.get("due_date"), amount, concession)
                        .query(UUID.class).optional().orElse(null);
                if (lineId == null) continue;
                created++;
                ledger(inst, studentId, lineId, "CHARGE", amount, BigDecimal.ZERO, "Fee charged: " + desc, null);
                if (concession.signum() > 0) ledger(inst, studentId, lineId, "CONCESSION", BigDecimal.ZERO, concession, "Concession " + concessionPct + "%", null);
            }
        }
        return created;
    }

    void ledger(UUID inst, UUID studentId, UUID lineId, String type, BigDecimal debit, BigDecimal credit, String narration, String reference) {
        jdbc.sql("""
                INSERT INTO fee_ledger_entry (institution_id, student_id, student_fee_id, entry_type, debit, credit, narration, reference, created_by)
                VALUES (?,?,?,?,?,?,?,?,?)""")
                .params(inst, studentId, lineId, type, debit, credit, narration, reference, Auth.optional().map(u -> u.userId()).orElse(null)).update();
    }

    /** Fee account view with live fine preview. Access: fees.read with OWN/CHILDREN/ALL scope. */
    public Map<String, Object> account(UUID studentId) {
        access.assertAccess("fees.read", studentId);
        LocalDate today = LocalDate.now();
        var lines = jdbc.sql("""
                SELECT sf.id, sf.description, sf.due_date AS "dueDate", sf.amount, sf.concession_amount AS "concession", sf.fine_amount AS "fine",
                       sf.fine_waived AS "fineWaived", sf.paid_amount AS "paid", sf.status, fc.name AS "category", fc.code AS "categoryCode",
                       """ + OUTSTANDING + """
                        \sAS outstanding, lp.fine_type, lp.amount AS lp_amount, lp.percent AS lp_percent, lp.grace_days, lp.max_amount
                FROM student_fee sf JOIN fee_structure fs ON fs.id = sf.fee_structure_id JOIN fee_category fc ON fc.id = fs.fee_category_id
                LEFT JOIN late_fine_policy lp ON lp.id = fs.late_fine_policy_id
                WHERE sf.student_id = ? AND sf.status <> 'CANCELLED' ORDER BY sf.due_date, sf.description""").param(studentId).query().listOfRows();
        BigDecimal totalDue = BigDecimal.ZERO, overdue = BigDecimal.ZERO, fines = BigDecimal.ZERO, paid = BigDecimal.ZERO, billed = BigDecimal.ZERO;
        LocalDate nextDue = null;
        for (var l : lines) {
            BigDecimal out = (BigDecimal) l.get("outstanding");
            LocalDate due = ((java.sql.Date) l.get("dueDate")).toLocalDate();
            long daysOverdue = Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(due, today));
            l.put("daysOverdue", out.signum() > 0 ? daysOverdue : 0);
            Object type = l.remove("fine_type");
            var policy = type == null ? null : new LateFineCalculator.Policy((String) type, (BigDecimal) l.remove("lp_amount"),
                    (BigDecimal) l.remove("lp_percent"), ((Number) l.remove("grace_days")).intValue(), (BigDecimal) l.remove("max_amount"));
            l.keySet().removeIf(k -> k.startsWith("lp_") || k.equals("grace_days") || k.equals("max_amount"));
            l.put("finePolicy", policy == null ? "No late fine" : describe(policy));
            billed = billed.add(((BigDecimal) l.get("amount")).subtract((BigDecimal) l.get("concession")));
            paid = paid.add((BigDecimal) l.get("paid"));
            fines = fines.add(((BigDecimal) l.get("fine")).subtract((BigDecimal) l.get("fineWaived")));
            totalDue = totalDue.add(out);
            if (out.signum() > 0 && daysOverdue > 0) overdue = overdue.add(out);
            if (out.signum() > 0 && !due.isBefore(today) && (nextDue == null || due.isBefore(nextDue))) nextDue = due;
        }
        var receipts = jdbc.sql("""
                SELECT r.id, r.receipt_no AS "receiptNo", r.amount, r.payment_method AS "method", r.issued_at AS "issuedAt"
                FROM receipt r WHERE r.student_id = ? ORDER BY r.issued_at DESC""").param(studentId).query().listOfRows();
        var ledger = jdbc.sql("""
                SELECT id, entry_type AS "type", debit, credit, narration, reference, created_at AS "createdAt"
                FROM fee_ledger_entry WHERE student_id = ? ORDER BY id""").param(studentId).query().listOfRows();
        BigDecimal running = BigDecimal.ZERO;
        for (var e : ledger) {
            running = running.add((BigDecimal) e.get("debit")).subtract((BigDecimal) e.get("credit"));
            e.put("balance", running);
        }
        var student = jdbc.sql("""
                SELECT s.first_name || ' ' || s.last_name AS name, s.admission_no AS "admissionNo", cg.name || ' ' || sec.name AS "className"
                FROM student s LEFT JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE' LEFT JOIN section sec ON sec.id = en.section_id
                LEFT JOIN class_group cg ON cg.id = sec.class_group_id WHERE s.id = ?""").param(studentId).query().singleRow();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("student", student);
        out.put("lines", lines);
        out.put("summary", Map.of("billed", billed, "paid", paid, "outstanding", totalDue, "overdue", overdue, "fines", fines,
                "nextDueDate", nextDue == null ? "" : nextDue.toString()));
        out.put("receipts", receipts);
        out.put("ledger", ledger);
        out.put("orders", jdbc.sql("""
                SELECT id, order_ref AS "orderRef", amount, status, provider, created_at AS "createdAt", expires_at AS "expiresAt"
                FROM payment_order WHERE student_id = ? ORDER BY created_at DESC LIMIT 10""").param(studentId).query().listOfRows());
        return out;
    }

    static String describe(LateFineCalculator.Policy p) {
        String base = switch (p.type()) {
            case "FIXED" -> "₹" + p.amount().stripTrailingZeros().toPlainString() + " once";
            case "DAILY" -> "₹" + p.amount().stripTrailingZeros().toPlainString() + " per day";
            case "MONTHLY" -> "₹" + p.amount().stripTrailingZeros().toPlainString() + " per month";
            case "PERCENT" -> p.percent().stripTrailingZeros().toPlainString() + "% once";
            case "PERCENT_MONTHLY" -> p.percent().stripTrailingZeros().toPlainString() + "% per month";
            default -> "None";
        };
        return base + (p.graceDays() > 0 ? " after " + p.graceDays() + " grace days" : "") +
                (p.maxAmount() != null ? ", max ₹" + p.maxAmount().stripTrailingZeros().toPlainString() : "");
    }

    /**
     * Posts late fines up to {@code asOf} for the current tenant. Each line's
     * fine is recomputed from policy; only the increase is posted (a FINE
     * ledger entry referenced by date, unique per line/day), so the job is
     * idempotent and safe to re-run.
     */
    @Transactional
    public int applyLateFines(LocalDate asOf) {
        UUID inst = TenantContext.requireInstitutionId();
        var lines = jdbc.sql("""
                SELECT sf.id, sf.student_id, sf.due_date, sf.fine_amount, (sf.amount - sf.concession_amount - sf.paid_amount + sf.fine_amount - sf.fine_waived) AS outstanding,
                       (sf.amount - sf.concession_amount) AS principal, lp.fine_type, lp.amount, lp.percent, lp.grace_days, lp.max_amount
                FROM student_fee sf JOIN fee_structure fs ON fs.id = sf.fee_structure_id JOIN late_fine_policy lp ON lp.id = fs.late_fine_policy_id
                WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date < ? AND lp.fine_type <> 'NONE' FOR UPDATE OF sf""")
                .param(asOf).query().listOfRows();
        int posted = 0;
        for (var l : lines) {
            var policy = new LateFineCalculator.Policy((String) l.get("fine_type"), (BigDecimal) l.get("amount"), (BigDecimal) l.get("percent"),
                    ((Number) l.get("grace_days")).intValue(), (BigDecimal) l.get("max_amount"));
            BigDecimal principal = (BigDecimal) l.get("principal");
            BigDecimal fine = LateFineCalculator.compute(policy, principal, ((java.sql.Date) l.get("due_date")).toLocalDate(), asOf);
            BigDecimal delta = fine.subtract((BigDecimal) l.get("fine_amount"));
            if (delta.signum() <= 0) continue;
            UUID lineId = (UUID) l.get("id");
            UUID studentId = (UUID) l.get("student_id");
            int inserted = jdbc.sql("""
                    INSERT INTO fee_ledger_entry (institution_id, student_id, student_fee_id, entry_type, debit, credit, narration, reference)
                    VALUES (?,?,?,'FINE',?,0,?,?) ON CONFLICT (student_fee_id, reference) WHERE entry_type = 'FINE' DO NOTHING""")
                    .params(inst, studentId, lineId, delta, "Late fine as of " + asOf, "FINE:" + asOf).update();
            if (inserted == 0) continue;
            jdbc.sql("UPDATE student_fee SET fine_amount = ?, fine_calculated_on = ? WHERE id = ?").params(fine, asOf, lineId).update();
            events.publishEvent(new DomainEvents.LateFineApplied(inst, lineId, studentId, delta, asOf));
            posted++;
        }
        return posted;
    }

    @Transactional
    public void waiveFine(UUID studentFeeId, BigDecimal amount, String reason) {
        Auth.require("fees.waive");
        if (reason == null || reason.isBlank()) throw ApiException.badRequest("A reason is required");
        var l = jdbc.sql("SELECT student_id, fine_amount, fine_waived FROM student_fee WHERE id = ? FOR UPDATE").param(studentFeeId)
                .query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Fee line"));
        BigDecimal waivable = ((BigDecimal) l.get("fine_amount")).subtract((BigDecimal) l.get("fine_waived"));
        if (amount.signum() <= 0 || amount.compareTo(waivable) > 0) throw ApiException.badRequest("Waiver must be between 0 and " + waivable);
        jdbc.sql("UPDATE student_fee SET fine_waived = fine_waived + ? WHERE id = ?").params(amount, studentFeeId).update();
        ledger(TenantContext.requireInstitutionId(), (UUID) l.get("student_id"), studentFeeId, "WAIVER", BigDecimal.ZERO, amount, "Fine waiver: " + reason, null);
        refreshStatus(studentFeeId);
        audit.record("FINE_WAIVED", "student_fee", studentFeeId, Map.of("fineWaived", l.get("fine_waived")), Map.of("amount", amount, "reason", reason));
    }

    void refreshStatus(UUID lineId) {
        jdbc.sql("""
                UPDATE student_fee sf SET status = CASE WHEN\s""" + OUTSTANDING + """
                 <= 0 THEN 'PAID' WHEN sf.paid_amount > 0 THEN 'PARTIAL' ELSE 'DUE' END WHERE id = ?""").param(lineId).update();
    }

    // ------------------------------------------------------------ configuration
    public Map<String, Object> configuration() {
        Auth.require("fees.read");
        return Map.of(
            "categories", jdbc.sql("SELECT id, code, name FROM fee_category ORDER BY name").query().listOfRows(),
            "finePolicies", jdbc.sql("SELECT id, name, fine_type AS \"type\", amount, percent, grace_days AS \"graceDays\", max_amount AS \"maxAmount\" FROM late_fine_policy ORDER BY name").query().listOfRows(),
            "structures", jdbc.sql("""
                    SELECT fs.id, fs.name, fs.amount, fs.applicability, fs.active, fc.name AS category, cg.name AS "className", p.name AS program,
                           lp.name AS "finePolicy", ay.name AS "academicYear",
                           (SELECT json_agg(json_build_object('label', i.label, 'dueDate', i.due_date, 'percent', i.percent) ORDER BY i.due_date)
                              FROM fee_installment i WHERE i.fee_structure_id = fs.id) AS installments,
                           (SELECT count(DISTINCT student_id) FROM student_fee sf WHERE sf.fee_structure_id = fs.id) AS students
                    FROM fee_structure fs JOIN fee_category fc ON fc.id = fs.fee_category_id JOIN academic_year ay ON ay.id = fs.academic_year_id
                    LEFT JOIN class_group cg ON cg.id = fs.class_group_id LEFT JOIN program p ON p.id = fs.program_id
                    LEFT JOIN late_fine_policy lp ON lp.id = fs.late_fine_policy_id ORDER BY fc.name, cg.name NULLS FIRST""").query().listOfRows());
    }

    public record FinePolicyInput(String name, String type, BigDecimal amount, BigDecimal percent, int graceDays, BigDecimal maxAmount) {}

    @Transactional
    public UUID saveFinePolicy(FinePolicyInput in) {
        Auth.require("fees.configure");
        if (!Set.of("NONE", "FIXED", "DAILY", "MONTHLY", "PERCENT", "PERCENT_MONTHLY").contains(in.type())) throw ApiException.badRequest("Unknown fine type");
        UUID id = jdbc.sql("""
                INSERT INTO late_fine_policy (institution_id, name, fine_type, amount, percent, grace_days, max_amount) VALUES (?,?,?,?,?,?,?) RETURNING id""")
                .params(TenantContext.requireInstitutionId(), in.name(), in.type(), Optional.ofNullable(in.amount()).orElse(BigDecimal.ZERO),
                        Optional.ofNullable(in.percent()).orElse(BigDecimal.ZERO), in.graceDays(), in.maxAmount()).query(UUID.class).single();
        audit.record("FINE_POLICY_CREATED", "late_fine_policy", id, null, in);
        return id;
    }

    public record InstallmentInput(String label, LocalDate dueDate, BigDecimal percent) {}
    public record StructureInput(String name, UUID feeCategoryId, UUID classGroupId, UUID programId, String applicability,
                                 BigDecimal amount, UUID finePolicyId, List<InstallmentInput> installments) {}

    @Transactional
    public UUID saveStructure(StructureInput in) {
        Auth.require("fees.configure");
        if (in.amount() == null || in.amount().signum() < 0) throw ApiException.badRequest("Amount must be zero or more");
        BigDecimal pct = in.installments().stream().map(InstallmentInput::percent).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pct.compareTo(BigDecimal.valueOf(100)) != 0) throw ApiException.badRequest("Instalment percentages must add up to 100");
        UUID inst = TenantContext.requireInstitutionId();
        UUID year = jdbc.sql("SELECT id FROM academic_year WHERE is_current").query(UUID.class).single();
        UUID id = jdbc.sql("""
                INSERT INTO fee_structure (institution_id, academic_year_id, fee_category_id, name, program_id, class_group_id, applicability, amount, late_fine_policy_id)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, year, in.feeCategoryId(), in.name(), in.programId(), in.classGroupId(), in.applicability(), in.amount(), in.finePolicyId())
                .query(UUID.class).single();
        for (var i : in.installments()) {
            jdbc.sql("INSERT INTO fee_installment (institution_id, fee_structure_id, label, due_date, percent) VALUES (?,?,?,?,?)")
                    .params(inst, id, i.label(), i.dueDate(), i.percent()).update();
        }
        audit.record("FEE_STRUCTURE_CREATED", "fee_structure", id, null, in);
        return id;
    }

    /** Allocates a (new) structure to all currently enrolled students it applies to. */
    @Transactional
    public int allocateAll() {
        Auth.require("fees.configure");
        UUID year = jdbc.sql("SELECT id FROM academic_year WHERE is_current").query(UUID.class).single();
        int n = 0;
        for (UUID sid : jdbc.sql("SELECT student_id FROM enrolment WHERE academic_year_id = ? AND status = 'ACTIVE'").param(year).query(UUID.class).list()) {
            n += allocateForStudent(sid, year);
        }
        audit.record("FEES_ALLOCATED", "fee_structure", null, null, Map.of("linesCreated", n));
        return n;
    }

    // ------------------------------------------------------------ concessions
    @Transactional
    public UUID requestConcession(UUID studentId, UUID categoryId, String type, BigDecimal percent, String reason) {
        Auth.require("fees.collect");
        if (percent.signum() <= 0 || percent.compareTo(BigDecimal.valueOf(100)) > 0) throw ApiException.badRequest("Percent must be 1–100");
        UUID id = jdbc.sql("""
                INSERT INTO concession (institution_id, student_id, fee_category_id, concession_type, percent, reason, requested_by)
                VALUES (?,?,?,?,?,?,?) RETURNING id""")
                .params(TenantContext.requireInstitutionId(), studentId, categoryId, type, percent, reason, Auth.user().userId()).query(UUID.class).single();
        audit.record("CONCESSION_REQUESTED", "concession", id, null, Map.of("studentId", studentId, "percent", percent));
        return id;
    }

    /** Approver must differ from requester (separation of duties). Applies to unpaid future lines. */
    @Transactional
    public void decideConcession(UUID id, boolean approve) {
        Auth.require("fees.waive");
        var c = jdbc.sql("SELECT student_id, fee_category_id, percent, requested_by, status FROM concession WHERE id = ? FOR UPDATE").param(id)
                .query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Concession"));
        if (!"PENDING".equals(c.get("status"))) throw ApiException.conflict("Already decided");
        if (Auth.user().userId().equals(c.get("requested_by"))) throw ApiException.forbidden("You cannot approve a concession you requested");
        jdbc.sql("UPDATE concession SET status = ?, approved_by = ? WHERE id = ?").params(approve ? "APPROVED" : "REJECTED", Auth.user().userId(), id).update();
        if (approve) {
            UUID inst = TenantContext.requireInstitutionId();
            for (var l : jdbc.sql("""
                    SELECT sf.id, sf.amount, sf.concession_amount FROM student_fee sf JOIN fee_structure fs ON fs.id = sf.fee_structure_id
                    WHERE sf.student_id = ? AND sf.status = 'DUE' AND sf.paid_amount = 0 AND (CAST(? AS uuid) IS NULL OR fs.fee_category_id = ?)""")
                    .params(c.get("student_id"), c.get("fee_category_id"), c.get("fee_category_id")).query().listOfRows()) {
                BigDecimal target = ((BigDecimal) l.get("amount")).multiply((BigDecimal) c.get("percent")).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal delta = target.subtract((BigDecimal) l.get("concession_amount"));
                if (delta.signum() <= 0) continue;
                jdbc.sql("UPDATE student_fee SET concession_amount = ? WHERE id = ?").params(target, l.get("id")).update();
                ledger(inst, (UUID) c.get("student_id"), (UUID) l.get("id"), "CONCESSION", BigDecimal.ZERO, delta, "Approved concession " + c.get("percent") + "%", "CONC:" + id);
                refreshStatus((UUID) l.get("id"));
            }
        }
        audit.record(approve ? "CONCESSION_APPROVED" : "CONCESSION_REJECTED", "concession", id, null, null);
    }

    public List<Map<String, Object>> concessions() {
        Auth.require("fees.read");
        return jdbc.sql("""
                SELECT c.id, s.first_name || ' ' || s.last_name AS student, c.concession_type AS type, c.percent, c.reason, c.status,
                       fc.name AS category, ru.full_name AS "requestedBy", au.full_name AS "approvedBy", c.created_at AS "createdAt"
                FROM concession c JOIN student s ON s.id = c.student_id LEFT JOIN fee_category fc ON fc.id = c.fee_category_id
                LEFT JOIN app_user ru ON ru.id = c.requested_by LEFT JOIN app_user au ON au.id = c.approved_by ORDER BY c.created_at DESC""")
                .query().listOfRows();
    }

    public List<Map<String, Object>> defaulters(int minDaysOverdue) {
        var f = access.filter("fees.read");
        return f.bind(jdbc.sql("""
                SELECT s.id, s.first_name || ' ' || s.last_name AS name, s.admission_no AS "admissionNo", cg.name || ' ' || sec.name AS "className",
                       sum(""" + OUTSTANDING + """
                       ) AS outstanding, min(sf.due_date) AS "oldestDue", max(current_date - sf.due_date) AS "daysOverdue",
                       (SELECT g.phone FROM student_guardian sg JOIN guardian g ON g.id = sg.guardian_id WHERE sg.student_id = s.id AND sg.is_primary LIMIT 1) AS "guardianPhone"
                FROM student_fee sf JOIN student s ON s.id = sf.student_id LEFT JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE'
                LEFT JOIN section sec ON sec.id = en.section_id LEFT JOIN class_group cg ON cg.id = sec.class_group_id
                WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date <= current_date - :days AND\s""" + f.sql() + """
                 \sGROUP BY s.id, cg.name, sec.name HAVING sum(""" + OUTSTANDING + ") > 0 ORDER BY outstanding DESC LIMIT 500")
                .param("days", minDaysOverdue)).query().listOfRows();
    }

    public Map<String, Object> collectionSummary() {
        Auth.require("fees.read");
        return Map.of(
            "totals", jdbc.sql("""
                    SELECT coalesce(sum(sf.amount - sf.concession_amount), 0) AS billed, coalesce(sum(sf.paid_amount), 0) AS collected,
                           coalesce(sum(""" + OUTSTANDING + """
                           ) FILTER (WHERE sf.status IN ('DUE','PARTIAL')), 0) AS outstanding,
                           coalesce(sum(""" + OUTSTANDING + """
                           ) FILTER (WHERE sf.status IN ('DUE','PARTIAL') AND sf.due_date < current_date), 0) AS overdue,
                           coalesce(sum(sf.fine_amount - sf.fine_waived), 0) AS fines, coalesce(sum(sf.concession_amount), 0) AS concessions
                    FROM student_fee sf JOIN academic_year ay ON ay.id = sf.academic_year_id AND ay.is_current""").query().singleRow(),
            "byCategory", jdbc.sql("""
                    SELECT fc.name AS category, sum(sf.amount - sf.concession_amount) AS billed, sum(sf.paid_amount) AS collected
                    FROM student_fee sf JOIN fee_structure fs ON fs.id = sf.fee_structure_id JOIN fee_category fc ON fc.id = fs.fee_category_id
                    GROUP BY fc.name ORDER BY billed DESC""").query().listOfRows(),
            "monthly", jdbc.sql("""
                    SELECT to_char(date_trunc('month', issued_at), 'YYYY-MM') AS month, sum(amount) AS collected, count(*) AS receipts
                    FROM receipt WHERE issued_at > now() - interval '12 months' GROUP BY 1 ORDER BY 1""").query().listOfRows(),
            "recentReceipts", jdbc.sql("""
                    SELECT r.id, r.receipt_no AS "receiptNo", r.amount, r.payment_method AS method, r.issued_at AS "issuedAt",
                           s.first_name || ' ' || s.last_name AS student FROM receipt r JOIN student s ON s.id = r.student_id ORDER BY r.issued_at DESC LIMIT 15""")
                    .query().listOfRows());
    }
}
