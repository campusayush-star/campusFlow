package com.campusflow.payroll;

import com.campusflow.audit.AuditService;
import com.campusflow.common.crypto.FieldEncryptor;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.AccessScope;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Json;
import com.campusflow.common.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Payroll run lifecycle: DRAFT → CALCULATED (preview) → SUBMITTED → APPROVED
 * (different person, payroll.approve) → LOCKED (payslips published). Locked
 * runs are immutable. CampusFlow never transfers money: it exports bank
 * instructions for the institution's own banking channel after approval.
 */
@Service
public class PayrollService {
    private final JdbcClient jdbc;
    private final Json json;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final FieldEncryptor encryptor;

    public PayrollService(JdbcClient jdbc, Json json, AuditService audit, ApplicationEventPublisher events, FieldEncryptor encryptor) {
        this.jdbc = jdbc;
        this.json = json;
        this.audit = audit;
        this.events = events;
        this.encryptor = encryptor;
    }

    @Transactional
    public UUID createRun(int year, int month) {
        Auth.require("payroll.prepare");
        YearMonth ym = YearMonth.of(year, month);
        if (ym.isAfter(YearMonth.now())) throw ApiException.badRequest("Payroll cannot be prepared for a future month");
        UUID id = jdbc.sql("INSERT INTO payroll_run (institution_id, period_year, period_month, created_by) VALUES (?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), year, month, Auth.user().userId()).query(UUID.class).single();
        audit.record("PAYROLL_RUN_CREATED", "payroll_run", id, null, Map.of("period", ym.toString()));
        return id;
    }

    /** Steps 1–9 of the payroll process: attendance, leave, structure, payable days, overtime, earnings, deductions, net, preview. */
    @Transactional
    public Map<String, Object> calculate(UUID runId) {
        Auth.require("payroll.prepare");
        var run = run(runId, true);
        String status = (String) run.get("status");
        if (!Set.of("DRAFT", "CALCULATED").contains(status)) throw ApiException.conflict("Only draft or calculated runs can be recalculated");
        UUID inst = TenantContext.requireInstitutionId();
        YearMonth ym = YearMonth.of((Integer) run.get("period_year"), (Integer) run.get("period_month"));
        LocalDate start = ym.atDay(1), end = ym.atEndOfMonth();
        LocalDate countUntil = end.isAfter(LocalDate.now()) ? LocalDate.now() : end;
        var settings = settings();
        boolean unmarkedAsLop = jdbc.sql("SELECT coalesce((settings->'payroll'->>'unmarkedAsLop')::boolean, false) FROM institution").query(Boolean.class).single();
        Set<LocalDate> holidays = new HashSet<>(jdbc.sql("SELECT holiday_date FROM holiday WHERE holiday_date BETWEEN ? AND ?").params(start, end)
                .query(java.sql.Date.class).list().stream().map(java.sql.Date::toLocalDate).toList());
        var components = jdbc.sql("SELECT id, code, name, kind, calc_type, default_value, prorated FROM salary_component ORDER BY sequence").query().listOfRows();

        jdbc.sql("DELETE FROM payslip WHERE payroll_run_id = ?").param(runId).update();
        var employees = jdbc.sql("""
                SELECT e.id, e.employee_code, e.first_name || ' ' || e.last_name AS name, e.bank_account_enc, ss.id AS structure_id, ss.monthly_basic, ss.overtime_hourly_rate,
                       coalesce((SELECT sh.weekly_offs FROM employee_shift es JOIN shift sh ON sh.id = es.shift_id WHERE es.employee_id = e.id
                                 AND es.effective_from <= ? ORDER BY es.effective_from DESC LIMIT 1), 'SUN') AS weekly_offs, e.joining_date
                FROM employee e JOIN LATERAL (SELECT * FROM salary_structure s WHERE s.employee_id = e.id AND s.effective_from <= ? ORDER BY s.effective_from DESC LIMIT 1) ss ON TRUE
                WHERE e.status IN ('ACTIVE','ON_NOTICE') AND e.joining_date <= ?""").params(end, end, end).query().listOfRows();
        BigDecimal totalGross = BigDecimal.ZERO, totalDed = BigDecimal.ZERO, totalNet = BigDecimal.ZERO;
        int maxWorking = 0;
        List<Map<String, Object>> exceptions = new ArrayList<>();
        for (var e : employees) {
            UUID emp = (UUID) e.get("id");
            String offs = (String) e.get("weekly_offs");
            LocalDate joined = ((java.sql.Date) e.get("joining_date")).toLocalDate();
            int working = 0;
            List<LocalDate> workDates = new ArrayList<>();
            for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
                if (offs.contains(d.getDayOfWeek().name().substring(0, 3)) || holidays.contains(d)) continue;
                working++;
                if (!d.isBefore(joined)) workDates.add(d);
            }
            maxWorking = Math.max(maxWorking, working);
            Map<LocalDate, String> att = new HashMap<>();
            BigDecimal otMinutes = BigDecimal.ZERO;
            for (var a : jdbc.sql("SELECT work_date, status, overtime_minutes FROM staff_attendance WHERE employee_id = ? AND work_date BETWEEN ? AND ?")
                    .params(emp, start, end).query().listOfRows()) {
                att.put(((java.sql.Date) a.get("work_date")).toLocalDate(), (String) a.get("status"));
                otMinutes = otMinutes.add(BigDecimal.valueOf(((Number) a.get("overtime_minutes")).longValue()));
            }
            // approved unpaid leave days
            Set<LocalDate> unpaidLeave = new HashSet<>();
            for (var l : jdbc.sql("""
                    SELECT l.from_date, l.to_date, l.half_day FROM leave_request l JOIN leave_type t ON t.id = l.leave_type_id
                    WHERE l.employee_id = ? AND l.status = 'APPROVED' AND NOT t.paid AND l.from_date <= ? AND l.to_date >= ?""")
                    .params(emp, end, start).query().listOfRows()) {
                for (LocalDate d = ((java.sql.Date) l.get("from_date")).toLocalDate(); !d.isAfter(((java.sql.Date) l.get("to_date")).toLocalDate()); d = d.plusDays(1)) unpaidLeave.add(d);
            }
            BigDecimal lop = BigDecimal.valueOf(working - workDates.size());   // days before joining
            int unmarked = 0;
            for (LocalDate d : workDates) {
                String st = att.get(d);
                if (unpaidLeave.contains(d)) lop = lop.add(BigDecimal.ONE);
                else if ("ABSENT".equals(st)) lop = lop.add(BigDecimal.ONE);
                else if ("HALF_DAY".equals(st)) lop = lop.add(new BigDecimal("0.5"));
                else if (st == null && !d.isAfter(countUntil)) { unmarked++; if (unmarkedAsLop) lop = lop.add(BigDecimal.ONE); }
            }
            if (unmarked > 0) exceptions.add(Map.of("employee", e.get("name"), "unmarkedDays", unmarked, "treatedAs", unmarkedAsLop ? "LOP" : "Present"));
            BigDecimal reimb = jdbc.sql("SELECT coalesce(sum(amount), 0) FROM reimbursement_claim WHERE employee_id = ? AND status = 'APPROVED' AND payroll_run_id IS NULL")
                    .param(emp).query(BigDecimal.class).single();
            Map<UUID, BigDecimal> values = new HashMap<>();
            jdbc.sql("SELECT salary_component_id, value FROM salary_structure_line WHERE salary_structure_id = ?").param(e.get("structure_id"))
                    .query((rs, i) -> values.put((UUID) rs.getObject(1), rs.getBigDecimal(2))).list();
            List<PayrollCalculator.Component> comps = new ArrayList<>();
            for (var c : components) {
                if ("BASIC".equals(c.get("code"))) continue;
                BigDecimal v = values.get((UUID) c.get("id"));
                if (v == null) continue;   // component not part of this employee's structure
                comps.add(new PayrollCalculator.Component((String) c.get("code"), (String) c.get("name"), (String) c.get("kind"),
                        (String) c.get("calc_type"), v, (Boolean) c.get("prorated")));
            }
            var result = PayrollCalculator.calculate(new PayrollCalculator.Input((BigDecimal) e.get("monthly_basic"), comps, working,
                    BigDecimal.valueOf(working).subtract(lop), otMinutes.divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP),
                    (BigDecimal) e.get("overtime_hourly_rate"), reimb, settings));
            String bank = e.get("bank_account_enc") == null ? null : FieldEncryptor.mask(encryptor.decrypt((String) e.get("bank_account_enc")), 4);
            jdbc.sql("""
                    INSERT INTO payslip (institution_id, payroll_run_id, employee_id, working_days, payable_days, lop_days, overtime_hours, gross, total_deductions, net_pay, lines, bank_account_masked)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""")
                    .params(inst, runId, emp, working, BigDecimal.valueOf(working).subtract(result.lopDays()), result.lopDays(),
                            otMinutes.divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP), result.gross(), result.deductions(), result.net(),
                            json.jsonb(result.lines()), bank).update();
            totalGross = totalGross.add(result.gross());
            totalDed = totalDed.add(result.deductions());
            totalNet = totalNet.add(result.net());
        }
        jdbc.sql("""
                UPDATE payroll_run SET status = 'CALCULATED', working_days = ?, employee_count = ?, total_gross = ?, total_deductions = ?, total_net = ?, calculated_at = now()
                WHERE id = ?""").params(maxWorking, employees.size(), totalGross, totalDed, totalNet, runId).update();
        audit.record("PAYROLL_CALCULATED", "payroll_run", runId, null, Map.of("employees", employees.size(), "net", totalNet));
        return Map.of("employees", employees.size(), "totalGross", totalGross, "totalDeductions", totalDed, "totalNet", totalNet, "exceptions", exceptions);
    }

    @Transactional
    public void submit(UUID runId) {
        Auth.require("payroll.prepare");
        var run = run(runId, true);
        if (!"CALCULATED".equals(run.get("status"))) throw ApiException.conflict("Calculate the payroll before submitting it");
        jdbc.sql("UPDATE payroll_run SET status = 'SUBMITTED', submitted_by = ?, submitted_at = now() WHERE id = ?").params(Auth.user().userId(), runId).update();
        audit.record("PAYROLL_SUBMITTED", "payroll_run", runId, Map.of("status", "CALCULATED"), Map.of("status", "SUBMITTED"));
        events.publishEvent(new DomainEvents.PayrollSubmitted(TenantContext.requireInstitutionId(), runId, (Integer) run.get("period_year"), (Integer) run.get("period_month")));
    }

    @Transactional
    public void approve(UUID runId) {
        Auth.require("payroll.approve");
        var run = run(runId, true);
        if (!"SUBMITTED".equals(run.get("status"))) throw ApiException.conflict("Only submitted payroll can be approved");
        UUID me = Auth.user().userId();
        if (me.equals(run.get("submitted_by")) || me.equals(run.get("created_by"))) {
            throw ApiException.forbidden("Separation of duties: the person who prepared or submitted payroll cannot approve it");
        }
        jdbc.sql("UPDATE payroll_run SET status = 'APPROVED', approved_by = ?, approved_at = now() WHERE id = ?").params(me, runId).update();
        audit.record("PAYROLL_APPROVED", "payroll_run", runId, Map.of("status", "SUBMITTED"), Map.of("status", "APPROVED"));
    }

    @Transactional
    public void reject(UUID runId, String note) {
        Auth.require("payroll.approve");
        var run = run(runId, true);
        if (!"SUBMITTED".equals(run.get("status"))) throw ApiException.conflict("Only submitted payroll can be returned");
        jdbc.sql("UPDATE payroll_run SET status = 'CALCULATED', notes = ? WHERE id = ?").params(note, runId).update();
        audit.record("PAYROLL_RETURNED", "payroll_run", runId, null, Map.of("note", String.valueOf(note)));
    }

    /** Locks an approved run: payslips become visible to employees, reimbursements are marked paid, the run becomes immutable. */
    @Transactional
    public void lock(UUID runId) {
        Auth.require("payroll.approve");
        var run = run(runId, true);
        if (!"APPROVED".equals(run.get("status"))) throw ApiException.conflict("Only approved payroll can be locked");
        jdbc.sql("UPDATE payroll_run SET status = 'LOCKED', locked_at = now() WHERE id = ?").param(runId).update();
        jdbc.sql("""
                UPDATE reimbursement_claim rc SET status = 'PAID', payroll_run_id = ? WHERE status = 'APPROVED' AND payroll_run_id IS NULL
                AND EXISTS (SELECT 1 FROM payslip p WHERE p.payroll_run_id = ? AND p.employee_id = rc.employee_id)""").params(runId, runId).update();
        audit.record("PAYROLL_LOCKED", "payroll_run", runId, Map.of("status", "APPROVED"), Map.of("status", "LOCKED"));
        events.publishEvent(new DomainEvents.PayrollProcessed(TenantContext.requireInstitutionId(), runId, (Integer) run.get("period_year"), (Integer) run.get("period_month")));
    }

    @Transactional
    public void cancel(UUID runId) {
        Auth.require("payroll.prepare");
        var run = run(runId, true);
        if (Set.of("APPROVED", "LOCKED").contains(run.get("status"))) throw ApiException.conflict("Approved or locked payroll cannot be cancelled; post a correction in the next run");
        jdbc.sql("UPDATE payroll_run SET status = 'CANCELLED' WHERE id = ?").param(runId).update();
        audit.record("PAYROLL_CANCELLED", "payroll_run", runId, null, null);
    }

    /** Bank payment instruction file (CSV). Requires approval rights and sensitive-data rights; audited. */
    public String bankExport(UUID runId) {
        Auth.require("payroll.approve");
        Auth.require("employee.sensitive.read");
        var run = run(runId, false);
        if (!Set.of("APPROVED", "LOCKED").contains(run.get("status"))) throw ApiException.conflict("Bank instructions are available only after approval");
        StringBuilder csv = new StringBuilder("employee_code,employee_name,account_number,ifsc,amount,narration\n");
        for (var p : jdbc.sql("""
                SELECT e.employee_code, e.first_name || ' ' || e.last_name AS name, e.bank_account_enc, e.bank_ifsc, p.net_pay
                FROM payslip p JOIN employee e ON e.id = p.employee_id WHERE p.payroll_run_id = ? ORDER BY e.employee_code""").param(runId).query().listOfRows()) {
            String acct = p.get("bank_account_enc") == null ? "" : encryptor.decrypt((String) p.get("bank_account_enc"));
            csv.append(p.get("employee_code")).append(',').append(csvSafe((String) p.get("name"))).append(',').append(acct).append(',')
                    .append(Objects.toString(p.get("bank_ifsc"), "")).append(',').append(p.get("net_pay")).append(',')
                    .append("SALARY ").append(run.get("period_month")).append('/').append(run.get("period_year")).append('\n');
        }
        audit.record("PAYROLL_BANK_EXPORT", "payroll_run", runId, null, null);
        return csv.toString();
    }

    static String csvSafe(String v) {
        String s = v == null ? "" : v;
        if (s.matches("^[=+\\-@].*")) s = "'" + s;   // spreadsheet formula injection guard
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    public List<Map<String, Object>> runs() {
        Auth.require("payroll.read");
        if (Auth.user().scope("payroll.read") != AccessScope.ALL && !Auth.user().has("payroll.prepare")) throw ApiException.forbidden("Payroll runs are restricted");
        return jdbc.sql("""
                SELECT r.id, r.period_year AS year, r.period_month AS month, r.status, r.working_days AS "workingDays", r.employee_count AS "employees",
                       r.total_gross AS "totalGross", r.total_deductions AS "totalDeductions", r.total_net AS "totalNet", r.notes,
                       cu.full_name AS "createdBy", su.full_name AS "submittedBy", au.full_name AS "approvedBy", r.approved_at AS "approvedAt", r.locked_at AS "lockedAt"
                FROM payroll_run r LEFT JOIN app_user cu ON cu.id = r.created_by LEFT JOIN app_user su ON su.id = r.submitted_by LEFT JOIN app_user au ON au.id = r.approved_by
                WHERE r.status <> 'CANCELLED' ORDER BY r.period_year DESC, r.period_month DESC""").query().listOfRows();
    }

    public Map<String, Object> runDetail(UUID runId) {
        Auth.require("payroll.read");
        if (Auth.user().scope("payroll.read") != AccessScope.ALL && !Auth.user().has("payroll.prepare")) throw ApiException.forbidden("Payroll runs are restricted");
        Map<String, Object> out = new LinkedHashMap<>(run(runId, false));
        out.put("payslips", jdbc.sql("""
                SELECT p.id, e.employee_code AS code, e.first_name || ' ' || e.last_name AS employee, d.name AS department, e.staff_category AS category,
                       p.working_days AS "workingDays", p.payable_days AS "payableDays", p.lop_days AS "lopDays", p.overtime_hours AS "overtimeHours",
                       p.gross, p.total_deductions AS deductions, p.net_pay AS net, p.bank_account_masked AS "bankAccount"
                FROM payslip p JOIN employee e ON e.id = p.employee_id LEFT JOIN department d ON d.id = e.department_id
                WHERE p.payroll_run_id = ? ORDER BY d.name, e.first_name""").param(runId).query().listOfRows());
        out.put("byDepartment", jdbc.sql("""
                SELECT coalesce(d.name, 'Unassigned') AS department, count(*) AS employees, sum(p.gross) AS gross, sum(p.net_pay) AS net
                FROM payslip p JOIN employee e ON e.id = p.employee_id LEFT JOIN department d ON d.id = e.department_id
                WHERE p.payroll_run_id = ? GROUP BY d.name ORDER BY gross DESC""").param(runId).query().listOfRows());
        return out;
    }

    /** Payslip access: own payslips only once the run is LOCKED; payroll staff (ALL scope) can view any. */
    public Map<String, Object> payslip(UUID payslipId) {
        AccessScope scope = Auth.require("payroll.read");
        var p = jdbc.sql("""
                SELECT p.id, p.employee_id AS "employeeId", r.status AS "runStatus", r.period_year AS year, r.period_month AS month, e.employee_code AS code,
                       e.first_name || ' ' || e.last_name AS employee, d.name AS department, ds.name AS designation, p.working_days AS "workingDays",
                       p.payable_days AS "payableDays", p.lop_days AS "lopDays", p.overtime_hours AS "overtimeHours", p.gross, p.total_deductions AS deductions,
                       p.net_pay AS net, p.lines::text AS lines, p.bank_account_masked AS "bankAccount", i.name AS institution, i.address AS "institutionAddress"
                FROM payslip p JOIN payroll_run r ON r.id = p.payroll_run_id JOIN employee e ON e.id = p.employee_id JOIN institution i ON i.id = p.institution_id
                LEFT JOIN department d ON d.id = e.department_id LEFT JOIN designation ds ON ds.id = e.designation_id WHERE p.id = ?""")
                .param(payslipId).query().listOfRows().stream().findFirst().orElseThrow(() -> ApiException.notFound("Payslip"));
        boolean own = p.get("employeeId").equals(Auth.user().employeeId());
        if (scope != AccessScope.ALL && !(own && "LOCKED".equals(p.get("runStatus")))) throw ApiException.notFound("Payslip");
        p.put("lines", json.read((String) p.get("lines"), new TypeReference<List<Map<String, Object>>>() {}));
        return p;
    }

    public List<Map<String, Object>> myPayslips() {
        Auth.require("payroll.read");
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        return jdbc.sql("""
                SELECT p.id, r.period_year AS year, r.period_month AS month, p.gross, p.total_deductions AS deductions, p.net_pay AS net,
                       p.payable_days AS "payableDays", p.lop_days AS "lopDays", r.locked_at AS "paidOn"
                FROM payslip p JOIN payroll_run r ON r.id = p.payroll_run_id WHERE p.employee_id = ? AND r.status = 'LOCKED'
                ORDER BY r.period_year DESC, r.period_month DESC""").param(emp).query().listOfRows();
    }

    // ---- reimbursements
    @Transactional
    public UUID claim(String category, String description, BigDecimal amount, LocalDate date) {
        UUID emp = Optional.ofNullable(Auth.user().employeeId()).orElseThrow(() -> ApiException.forbidden("No employee record is linked to this account"));
        if (amount == null || amount.signum() <= 0) throw ApiException.badRequest("Amount must be positive");
        UUID id = jdbc.sql("INSERT INTO reimbursement_claim (institution_id, employee_id, category, description, amount, claim_date) VALUES (?,?,?,?,?,?) RETURNING id")
                .params(TenantContext.requireInstitutionId(), emp, category, description, amount, date).query(UUID.class).single();
        audit.record("REIMBURSEMENT_CLAIMED", "reimbursement_claim", id, null, Map.of("amount", amount));
        return id;
    }

    @Transactional
    public void decideClaim(UUID id, boolean approve) {
        Auth.require("payroll.prepare");
        var c = jdbc.sql("SELECT employee_id, status FROM reimbursement_claim WHERE id = ?").param(id).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Claim"));
        if (c.get("employee_id").equals(Auth.user().employeeId())) throw ApiException.forbidden("You cannot approve your own claim");
        if (!"PENDING".equals(c.get("status"))) throw ApiException.conflict("Already decided");
        jdbc.sql("UPDATE reimbursement_claim SET status = ?, approved_by = ? WHERE id = ?").params(approve ? "APPROVED" : "REJECTED", Auth.user().userId(), id).update();
        audit.record(approve ? "REIMBURSEMENT_APPROVED" : "REIMBURSEMENT_REJECTED", "reimbursement_claim", id, null, null);
    }

    public List<Map<String, Object>> claims(boolean mine) {
        var u = Auth.user();
        if (!mine) Auth.require("payroll.prepare");
        return jdbc.sql("""
                SELECT c.id, e.first_name || ' ' || e.last_name AS employee, c.category, c.description, c.amount, c.claim_date AS "claimDate", c.status
                FROM reimbursement_claim c JOIN employee e ON e.id = c.employee_id WHERE (NOT :mine OR c.employee_id = :emp) ORDER BY c.created_at DESC LIMIT 200""")
                .param("mine", mine).param("emp", u.employeeId()).query().listOfRows();
    }

    private Map<String, Object> run(UUID id, boolean lock) {
        return jdbc.sql("SELECT * FROM payroll_run WHERE id = ?" + (lock ? " FOR UPDATE" : "")).param(id).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Payroll run"));
    }

    PayrollCalculator.Settings settings() {
        var s = jdbc.sql("SELECT pf_rate_percent, pf_wage_ceiling, esi_rate_percent, esi_gross_ceiling, professional_tax_slabs::text AS slabs FROM payroll_settings")
                .query().singleRow();
        List<Map<String, Object>> raw = json.read((String) s.get("slabs"), new TypeReference<>() {});
        List<PayrollCalculator.Slab> slabs = raw.stream().map(m -> new PayrollCalculator.Slab(
                m.get("upTo") == null ? null : new BigDecimal(m.get("upTo").toString()), new BigDecimal(m.get("amount").toString()))).toList();
        return new PayrollCalculator.Settings((BigDecimal) s.get("pf_rate_percent"), (BigDecimal) s.get("pf_wage_ceiling"),
                (BigDecimal) s.get("esi_rate_percent"), (BigDecimal) s.get("esi_gross_ceiling"), slabs);
    }
}
