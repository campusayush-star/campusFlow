package com.campusflow.payroll;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure payroll arithmetic (no I/O) so it can be unit-tested exhaustively.
 * Proration uses payable days / working days. Statutory rules are
 * configuration (rates, ceilings, slabs) supplied by the institution; the
 * defaults approximate common Indian practice and must be reviewed by the
 * institution's payroll adviser before production use.
 */
public final class PayrollCalculator {
    private PayrollCalculator() {}

    public record Component(String code, String name, String kind, String calcType, BigDecimal value, boolean prorated) {}
    public record Slab(BigDecimal upTo, BigDecimal amount) {}
    public record Settings(BigDecimal pfRate, BigDecimal pfCeiling, BigDecimal esiRate, BigDecimal esiCeiling, List<Slab> ptSlabs) {}
    public record Input(BigDecimal monthlyBasic, List<Component> components, int workingDays, BigDecimal payableDays,
                        BigDecimal overtimeHours, BigDecimal overtimeRate, BigDecimal reimbursements, Settings settings) {}
    public record Line(String code, String name, String kind, BigDecimal amount) {}
    public record Result(List<Line> lines, BigDecimal gross, BigDecimal deductions, BigDecimal net, BigDecimal lopDays) {}

    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public static Result calculate(Input in) {
        if (in.workingDays() <= 0) throw new IllegalArgumentException("Working days must be positive");
        BigDecimal payable = in.payableDays().max(BigDecimal.ZERO).min(BigDecimal.valueOf(in.workingDays()));
        BigDecimal factor = payable.divide(BigDecimal.valueOf(in.workingDays()), 6, RoundingMode.HALF_UP);
        List<Line> lines = new ArrayList<>();
        BigDecimal basic = money(in.monthlyBasic().multiply(factor));
        lines.add(new Line("BASIC", "Basic salary", "EARNING", basic));
        BigDecimal gross = basic;
        for (Component c : in.components()) {
            if (!"EARNING".equals(c.kind())) continue;
            BigDecimal amt = switch (c.calcType()) {
                case "FIXED" -> c.prorated() ? c.value().multiply(factor) : c.value();
                case "PERCENT_OF_BASIC" -> basic.multiply(c.value()).divide(HUNDRED, 6, RoundingMode.HALF_UP);
                default -> BigDecimal.ZERO;
            };
            amt = money(amt);
            if (amt.signum() > 0) { lines.add(new Line(c.code(), c.name(), "EARNING", amt)); gross = gross.add(amt); }
        }
        // percent-of-gross earnings are applied after fixed/basic-linked ones
        BigDecimal preGross = gross;
        for (Component c : in.components()) {
            if ("EARNING".equals(c.kind()) && "PERCENT_OF_GROSS".equals(c.calcType())) {
                BigDecimal amt = money(preGross.multiply(c.value()).divide(HUNDRED, 6, RoundingMode.HALF_UP));
                if (amt.signum() > 0) { lines.add(new Line(c.code(), c.name(), "EARNING", amt)); gross = gross.add(amt); }
            }
        }
        BigDecimal ot = money(in.overtimeHours().multiply(in.overtimeRate()));
        if (ot.signum() > 0) { lines.add(new Line("OVERTIME", "Overtime", "EARNING", ot)); gross = gross.add(ot); }

        BigDecimal deductions = BigDecimal.ZERO;
        Settings s = in.settings();
        for (Component c : in.components()) {
            if (!"DEDUCTION".equals(c.kind())) continue;
            BigDecimal amt = switch (c.calcType()) {
                case "PF" -> basic.min(s.pfCeiling()).multiply(s.pfRate()).divide(HUNDRED, 6, RoundingMode.HALF_UP);
                case "ESI" -> gross.compareTo(s.esiCeiling()) <= 0 ? gross.multiply(s.esiRate()).divide(HUNDRED, 6, RoundingMode.HALF_UP) : BigDecimal.ZERO;
                case "PROFESSIONAL_TAX" -> professionalTax(gross, s.ptSlabs());
                case "FIXED" -> c.value();
                case "PERCENT_OF_BASIC" -> basic.multiply(c.value()).divide(HUNDRED, 6, RoundingMode.HALF_UP);
                case "PERCENT_OF_GROSS" -> gross.multiply(c.value()).divide(HUNDRED, 6, RoundingMode.HALF_UP);
                default -> BigDecimal.ZERO;
            };
            amt = money(amt);
            if (amt.signum() > 0) { lines.add(new Line(c.code(), c.name(), "DEDUCTION", amt)); deductions = deductions.add(amt); }
        }
        BigDecimal reimb = money(in.reimbursements() == null ? BigDecimal.ZERO : in.reimbursements());
        if (reimb.signum() > 0) lines.add(new Line("REIMB", "Reimbursements", "REIMBURSEMENT", reimb));
        BigDecimal net = gross.subtract(deductions).add(reimb).max(BigDecimal.ZERO).setScale(0, RoundingMode.HALF_UP).setScale(2);
        BigDecimal lop = BigDecimal.valueOf(in.workingDays()).subtract(payable);
        return new Result(lines, money(gross), money(deductions), net, lop);
    }

    static BigDecimal professionalTax(BigDecimal gross, List<Slab> slabs) {
        for (Slab sl : slabs) {
            if (sl.upTo() == null || gross.compareTo(sl.upTo()) <= 0) return sl.amount();
        }
        return BigDecimal.ZERO;
    }

    static BigDecimal money(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP); }
}
