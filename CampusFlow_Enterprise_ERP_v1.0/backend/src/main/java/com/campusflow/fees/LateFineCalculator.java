package com.campusflow.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Pure late-fine policy engine. The fine is a function of the policy, the
 * outstanding principal and the number of days past (due date + grace).
 *
 * FIXED            one-time amount once the grace period has passed
 * DAILY            amount × chargeable days
 * MONTHLY          amount × started 30-day blocks
 * PERCENT          percent of principal, once
 * PERCENT_MONTHLY  percent of principal × started 30-day blocks
 * The result is capped at max_amount when configured, and never negative.
 */
public final class LateFineCalculator {
    private LateFineCalculator() {}

    public record Policy(String type, BigDecimal amount, BigDecimal percent, int graceDays, BigDecimal maxAmount) {}

    public static long chargeableDays(LocalDate dueDate, int graceDays, LocalDate asOf) {
        long days = ChronoUnit.DAYS.between(dueDate.plusDays(graceDays), asOf);
        return Math.max(0, days);
    }

    public static BigDecimal compute(Policy p, BigDecimal principal, LocalDate dueDate, LocalDate asOf) {
        if (p == null || "NONE".equals(p.type()) || principal == null || principal.signum() <= 0) return BigDecimal.ZERO.setScale(2);
        long days = chargeableDays(dueDate, p.graceDays(), asOf);
        if (days == 0) return BigDecimal.ZERO.setScale(2);
        long blocks = (days + 29) / 30;
        BigDecimal pct = p.percent() == null ? BigDecimal.ZERO : p.percent();
        BigDecimal amt = p.amount() == null ? BigDecimal.ZERO : p.amount();
        BigDecimal fine = switch (p.type()) {
            case "FIXED" -> amt;
            case "DAILY" -> amt.multiply(BigDecimal.valueOf(days));
            case "MONTHLY" -> amt.multiply(BigDecimal.valueOf(blocks));
            case "PERCENT" -> principal.multiply(pct).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            case "PERCENT_MONTHLY" -> principal.multiply(pct).multiply(BigDecimal.valueOf(blocks)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            default -> throw new IllegalArgumentException("Unknown fine type " + p.type());
        };
        if (p.maxAmount() != null && fine.compareTo(p.maxAmount()) > 0) fine = p.maxAmount();
        return fine.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
