package com.campusflow.fees;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusflow.fees.LateFineCalculator.Policy;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class LateFineCalculatorTest {
    static final LocalDate DUE = LocalDate.of(2026, 4, 10);
    static final BigDecimal PRINCIPAL = new BigDecimal("10000");

    @Test
    void noFineInsideGracePeriod() {
        Policy p = new Policy("DAILY", new BigDecimal("10"), null, 7, null);
        assertThat(LateFineCalculator.compute(p, PRINCIPAL, DUE, DUE.plusDays(7))).isEqualByComparingTo("0");
    }

    @Test
    void dailyFineCountsDaysAfterGraceAndRespectsCap() {
        Policy p = new Policy("DAILY", new BigDecimal("10"), null, 7, new BigDecimal("500"));
        assertThat(LateFineCalculator.compute(p, PRINCIPAL, DUE, DUE.plusDays(10))).isEqualByComparingTo("30.00");
        assertThat(LateFineCalculator.compute(p, PRINCIPAL, DUE, DUE.plusDays(200))).isEqualByComparingTo("500.00");
    }

    @Test
    void monthlyAndPercentPolicies() {
        assertThat(LateFineCalculator.compute(new Policy("MONTHLY", new BigDecimal("100"), null, 0, null), PRINCIPAL, DUE, DUE.plusDays(31)))
                .isEqualByComparingTo("200.00");
        assertThat(LateFineCalculator.compute(new Policy("PERCENT", null, new BigDecimal("2"), 0, null), PRINCIPAL, DUE, DUE.plusDays(1)))
                .isEqualByComparingTo("200.00");
        assertThat(LateFineCalculator.compute(new Policy("PERCENT_MONTHLY", null, new BigDecimal("1"), 0, null), PRINCIPAL, DUE, DUE.plusDays(45)))
                .isEqualByComparingTo("200.00");
    }

    @Test
    void nothingIsChargedWhenNothingIsOwedOrPolicyIsNone() {
        assertThat(LateFineCalculator.compute(new Policy("NONE", null, null, 0, null), PRINCIPAL, DUE, DUE.plusDays(90))).isEqualByComparingTo("0");
        assertThat(LateFineCalculator.compute(new Policy("FIXED", new BigDecimal("250"), null, 0, null), BigDecimal.ZERO, DUE, DUE.plusDays(90))).isEqualByComparingTo("0");
        assertThat(LateFineCalculator.compute(null, PRINCIPAL, DUE, DUE.plusDays(90))).isEqualByComparingTo("0");
    }
}
