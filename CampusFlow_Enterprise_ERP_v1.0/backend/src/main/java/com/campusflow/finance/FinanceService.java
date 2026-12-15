package com.campusflow.finance;

import com.campusflow.audit.AuditService;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Counters;
import com.campusflow.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Expenses (maker-checker), budgets vs actuals, other income, cash book and
 * the income &amp; expenditure statement. Approved vouchers are never edited:
 * a correction is a new voucher, and every decision is audited.
 */
@Service
public class FinanceService {
    private final JdbcClient jdbc;
    private final Counters counters;
    private final AuditService audit;

    public FinanceService(JdbcClient jdbc, Counters counters, AuditService audit) {
        this.jdbc = jdbc;
        this.counters = counters;
        this.audit = audit;
    }

    public Map<String, Object> masters() {
        Auth.require("finance.read");
        return Map.of(
                "categories", jdbc.sql("SELECT id, code, name FROM expense_category ORDER BY name").query().listOfRows(),
                "vendors", jdbc.sql("SELECT id, name, gstin, phone, email, service_type AS \"serviceType\" FROM vendor ORDER BY name").query().listOfRows(),
                "departments", jdbc.sql("SELECT id, name FROM department ORDER BY name").query().listOfRows());
    }

    @Transactional
    public UUID saveCategory(String code, String name) {
        Auth.require("budget.manage");
        return jdbc.sql("""
                INSERT INTO expense_category (institution_id, code, name) VALUES (?,?,?)
                ON CONFLICT (institution_id, code) DO UPDATE SET name = EXCLUDED.name RETURNING id""")
                .params(TenantContext.requireInstitutionId(), code.toUpperCase(Locale.ROOT), name).query(UUID.class).single();
    }

    @Transactional
    public UUID saveVendor(String name, String gstin, String phone, String email, String serviceType) {
        Auth.require("expense.create");
        return jdbc.sql("""
                INSERT INTO vendor (institution_id, name, gstin, phone, email, service_type) VALUES (?,?,?,?,?,?)
                ON CONFLICT (institution_id, name) DO UPDATE SET gstin = EXCLUDED.gstin, phone = EXCLUDED.phone,
                  email = EXCLUDED.email, service_type = EXCLUDED.service_type RETURNING id""")
                .params(TenantContext.requireInstitutionId(), name, gstin, phone, email, serviceType).query(UUID.class).single();
    }

    public List<Map<String, Object>> expenses(String status, LocalDate from, LocalDate to, UUID categoryId) {
        Auth.require("finance.read");
        return jdbc.sql("""
                SELECT v.id, v.voucher_no AS "voucherNo", v.description, v.bill_no AS "billNo", v.amount, v.expense_date AS "expenseDate",
                       v.payment_mode AS "paymentMode", v.status, v.decision_note AS "decisionNote", c.name AS category, c.id AS "categoryId",
                       d.name AS department, vn.name AS vendor, su.full_name AS "submittedBy", au.full_name AS "approvedBy", v.approved_at AS "approvedAt",
                       v.submitted_by AS "submittedById"
                FROM expense_voucher v JOIN expense_category c ON c.id = v.expense_category_id
                LEFT JOIN department d ON d.id = v.department_id LEFT JOIN vendor vn ON vn.id = v.vendor_id
                JOIN app_user su ON su.id = v.submitted_by LEFT JOIN app_user au ON au.id = v.approved_by
                WHERE (CAST(:st AS text) IS NULL OR v.status = :st)
                  AND (CAST(:f AS date) IS NULL OR v.expense_date >= :f) AND (CAST(:t AS date) IS NULL OR v.expense_date <= :t)
                  AND (CAST(:c AS uuid) IS NULL OR v.expense_category_id = :c)
                ORDER BY v.expense_date DESC, v.voucher_no DESC LIMIT 500""")
                .param("st", status).param("f", from).param("t", to).param("c", categoryId).query().listOfRows();
    }

    public record ExpenseInput(UUID categoryId, UUID departmentId, UUID vendorId, String description, String billNo,
                               BigDecimal amount, LocalDate expenseDate, String paymentMode) {}

    @Transactional
    public Map<String, Object> createExpense(ExpenseInput in) {
        Auth.require("expense.create");
        if (in.amount() == null || in.amount().signum() <= 0) throw ApiException.badRequest("Amount must be positive");
        if (in.description() == null || in.description().isBlank()) throw ApiException.badRequest("Description is required");
        if (in.expenseDate() == null || in.expenseDate().isAfter(LocalDate.now().plusDays(1))) throw ApiException.badRequest("Expense date cannot be in the future");
        UUID inst = TenantContext.requireInstitutionId();
        String no = "EXP/" + in.expenseDate().getYear() + "/" + String.format("%05d", counters.next(inst, "voucher:" + in.expenseDate().getYear()));
        UUID id = jdbc.sql("""
                INSERT INTO expense_voucher (institution_id, voucher_no, expense_category_id, department_id, vendor_id, description, bill_no, amount,
                  expense_date, payment_mode, submitted_by) VALUES (?,?,?,?,?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, no, in.categoryId(), in.departmentId(), in.vendorId(), in.description().trim(), in.billNo(), in.amount(),
                        in.expenseDate(), Optional.ofNullable(in.paymentMode()).orElse("BANK_TRANSFER"), Auth.user().userId())
                .query(UUID.class).single();
        audit.record("EXPENSE_SUBMITTED", "expense_voucher", id, null, Map.of("voucherNo", no, "amount", in.amount()));
        return Map.of("id", id, "voucherNo", no, "budget", budgetPosition(in.categoryId(), in.departmentId(), in.expenseDate()));
    }

    /** Maker-checker: the submitter can never approve their own voucher (also enforced by a DB constraint). */
    @Transactional
    public void decideExpense(UUID id, boolean approve, String note) {
        Auth.require("expense.approve");
        var v = jdbc.sql("SELECT status, submitted_by, amount FROM expense_voucher WHERE id = ? FOR UPDATE").param(id)
                .query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Voucher"));
        if (!"SUBMITTED".equals(v.get("status"))) throw ApiException.conflict("Only submitted vouchers can be decided");
        if (Auth.user().userId().equals(v.get("submitted_by"))) throw ApiException.forbidden("You cannot approve a voucher you submitted");
        if (!approve && (note == null || note.isBlank())) throw ApiException.badRequest("A reason is required to reject");
        jdbc.sql("UPDATE expense_voucher SET status = ?, approved_by = ?, approved_at = now(), decision_note = ? WHERE id = ?")
                .params(approve ? "APPROVED" : "REJECTED", Auth.user().userId(), note, id).update();
        audit.record(approve ? "EXPENSE_APPROVED" : "EXPENSE_REJECTED", "expense_voucher", id, Map.of("status", "SUBMITTED"), Map.of("note", String.valueOf(note)));
    }

    @Transactional
    public void markPaid(UUID id) {
        Auth.require("expense.approve");
        int n = jdbc.sql("UPDATE expense_voucher SET status = 'PAID' WHERE id = ? AND status = 'APPROVED'").param(id).update();
        if (n == 0) throw ApiException.conflict("Only approved vouchers can be marked paid");
        audit.record("EXPENSE_PAID", "expense_voucher", id, Map.of("status", "APPROVED"), Map.of("status", "PAID"));
    }

    private Map<String, Object> budgetPosition(UUID categoryId, UUID departmentId, LocalDate date) {
        var row = jdbc.sql("""
                SELECT b.amount AS budget, COALESCE((SELECT sum(v.amount) FROM expense_voucher v WHERE v.expense_category_id = b.expense_category_id
                    AND v.department_id IS NOT DISTINCT FROM b.department_id AND v.status IN ('SUBMITTED','APPROVED','PAID')
                    AND v.expense_date BETWEEN y.start_date AND y.end_date), 0) AS committed
                FROM budget b JOIN academic_year y ON y.id = b.academic_year_id
                WHERE b.expense_category_id = ? AND b.department_id IS NOT DISTINCT FROM ? AND ? BETWEEN y.start_date AND y.end_date""")
                .params(categoryId, departmentId, date).query().listOfRows();
        if (row.isEmpty()) return Map.of("hasBudget", false);
        BigDecimal budget = (BigDecimal) row.get(0).get("budget");
        BigDecimal committed = (BigDecimal) row.get(0).get("committed");
        return Map.of("hasBudget", true, "budget", budget, "committed", committed, "overBudget", committed.compareTo(budget) > 0);
    }

    public List<Map<String, Object>> budgets() {
        Auth.require("finance.read");
        return jdbc.sql("""
                SELECT b.id, c.name AS category, c.id AS "categoryId", d.name AS department, b.amount AS budget,
                       COALESCE(sum(v.amount) FILTER (WHERE v.status IN ('APPROVED','PAID')), 0) AS spent,
                       COALESCE(sum(v.amount) FILTER (WHERE v.status = 'SUBMITTED'), 0) AS pending
                FROM budget b JOIN academic_year y ON y.id = b.academic_year_id AND y.is_current
                JOIN expense_category c ON c.id = b.expense_category_id LEFT JOIN department d ON d.id = b.department_id
                LEFT JOIN expense_voucher v ON v.expense_category_id = b.expense_category_id AND v.department_id IS NOT DISTINCT FROM b.department_id
                     AND v.expense_date BETWEEN y.start_date AND y.end_date
                GROUP BY b.id, c.name, c.id, d.name, b.amount ORDER BY c.name""").query().listOfRows();
    }

    @Transactional
    public UUID saveBudget(UUID categoryId, UUID departmentId, BigDecimal amount) {
        Auth.require("budget.manage");
        if (amount == null || amount.signum() < 0) throw ApiException.badRequest("Budget must be zero or more");
        UUID year = jdbc.sql("SELECT id FROM academic_year WHERE is_current").query(UUID.class).optional()
                .orElseThrow(() -> ApiException.unprocessable("NO_ACADEMIC_YEAR", "No current academic year"));
        var before = jdbc.sql("SELECT id, amount FROM budget WHERE academic_year_id = ? AND expense_category_id = ? AND department_id IS NOT DISTINCT FROM ?")
                .params(year, categoryId, departmentId).query().listOfRows();
        UUID id;
        if (before.isEmpty()) {
            id = jdbc.sql("INSERT INTO budget (institution_id, academic_year_id, expense_category_id, department_id, amount) VALUES (?,?,?,?,?) RETURNING id")
                    .params(TenantContext.requireInstitutionId(), year, categoryId, departmentId, amount).query(UUID.class).single();
        } else {
            id = (UUID) before.get(0).get("id");
            jdbc.sql("UPDATE budget SET amount = ? WHERE id = ?").params(amount, id).update();
        }
        audit.record("BUDGET_SET", "budget", id, before.isEmpty() ? null : Map.of("amount", before.get(0).get("amount")), Map.of("amount", amount));
        return id;
    }

    @Transactional
    public UUID addIncome(String head, String description, BigDecimal amount, LocalDate date) {
        Auth.require("expense.create");
        if (amount == null || amount.signum() <= 0) throw ApiException.badRequest("Amount must be positive");
        UUID id = jdbc.sql("INSERT INTO other_income (institution_id, income_head, description, amount, income_date, created_by) VALUES (?,?,?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), head, description, amount, date, Auth.user().userId()).query(UUID.class).single();
        audit.record("INCOME_RECORDED", "other_income", id, null, Map.of("amount", amount, "head", head));
        return id;
    }

    public List<Map<String, Object>> incomes(LocalDate from, LocalDate to) {
        Auth.require("finance.read");
        return jdbc.sql("SELECT id, income_head AS head, description, amount, income_date AS date FROM other_income WHERE income_date BETWEEN ? AND ? ORDER BY income_date DESC")
                .params(from, to).query().listOfRows();
    }

    /** Income &amp; expenditure for a period: verified fee receipts + other income vs approved expenses + locked payroll. */
    public Map<String, Object> incomeExpenditure(LocalDate from, LocalDate to) {
        Auth.require("finance.read");
        var income = jdbc.sql("""
                SELECT 'Fee collection' AS head, COALESCE(sum(amount),0) AS amount FROM receipt WHERE issued_at::date BETWEEN :f AND :t
                UNION ALL SELECT income_head, sum(amount) FROM other_income WHERE income_date BETWEEN :f AND :t GROUP BY income_head""")
                .param("f", from).param("t", to).query().listOfRows();
        var expenditure = jdbc.sql("""
                SELECT c.name AS head, sum(v.amount) AS amount FROM expense_voucher v JOIN expense_category c ON c.id = v.expense_category_id
                WHERE v.status IN ('APPROVED','PAID') AND v.expense_date BETWEEN :f AND :t GROUP BY c.name
                UNION ALL SELECT 'Salaries (locked payroll)', COALESCE(sum(total_net),0) FROM payroll_run
                WHERE status = 'LOCKED' AND make_date(period_year, period_month, 1) BETWEEN date_trunc('month', CAST(:f AS date)) AND :t""")
                .param("f", from).param("t", to).query().listOfRows();
        BigDecimal ti = sum(income), te = sum(expenditure);
        return Map.of("from", from, "to", to, "income", income, "expenditure", expenditure, "totalIncome", ti, "totalExpenditure", te,
                "surplus", ti.subtract(te));
    }

    /** Day book of money in and out with a running balance. Fee receipts are verified payments only. */
    public Map<String, Object> cashbook(LocalDate from, LocalDate to, String mode) {
        Auth.require("finance.read");
        var rows = jdbc.sql("""
                SELECT * FROM (
                  SELECT issued_at::date AS date, 'RECEIPT' AS kind, receipt_no AS reference, 'Fee receipt' AS particulars, payment_method AS mode, amount AS inflow, 0::numeric AS outflow, issued_at AS ts
                  FROM receipt WHERE issued_at::date BETWEEN :f AND :t
                  UNION ALL SELECT income_date, 'INCOME', income_head, description, 'BANK_TRANSFER', amount, 0, income_date::timestamptz FROM other_income WHERE income_date BETWEEN :f AND :t
                  UNION ALL SELECT expense_date, 'EXPENSE', voucher_no, description, payment_mode, 0, amount, expense_date::timestamptz FROM expense_voucher WHERE status = 'PAID' AND expense_date BETWEEN :f AND :t
                ) x WHERE (CAST(:m AS text) IS NULL OR (CASE WHEN :m = 'CASH' THEN x.mode = 'CASH' ELSE x.mode <> 'CASH' END))
                ORDER BY date, ts""").param("f", from).param("t", to).param("m", mode).query().listOfRows();
        BigDecimal bal = BigDecimal.ZERO;
        List<Map<String, Object>> out = new ArrayList<>();
        for (var r : rows) {
            bal = bal.add((BigDecimal) r.get("inflow")).subtract((BigDecimal) r.get("outflow"));
            var m = new LinkedHashMap<>(r);
            m.remove("ts");
            m.put("balance", bal);
            out.add(m);
        }
        return Map.of("rows", out, "closingBalance", bal, "note", "Opening balance is not carried forward; reconcile against the bank statement.");
    }

    private static BigDecimal sum(List<Map<String, Object>> rows) {
        return rows.stream().map(r -> (BigDecimal) r.get("amount")).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
