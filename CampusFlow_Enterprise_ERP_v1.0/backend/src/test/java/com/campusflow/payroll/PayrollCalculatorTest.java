package com.campusflow.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusflow.payroll.PayrollCalculator.*;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PayrollCalculatorTest {
    static final Settings SETTINGS = new Settings(new BigDecimal("12"), new BigDecimal("15000"), new BigDecimal("0.75"), new BigDecimal("21000"),
            List.of(new Slab(new BigDecimal("15000"), BigDecimal.ZERO), new Slab(null, new BigDecimal("200"))));
    static final List<Component> COMPONENTS = List.of(
            new Component("HRA", "House rent allowance", "EARNING", "PERCENT_OF_BASIC", new BigDecimal("40"), true),
            new Component("TA", "Transport allowance", "EARNING", "FIXED", new BigDecimal("1600"), false),
            new Component("PF", "Provident fund", "DEDUCTION", "PF", BigDecimal.ZERO, false),
            new Component("ESI", "ESI", "DEDUCTION", "ESI", BigDecimal.ZERO, false),
            new Component("PT", "Professional tax", "DEDUCTION", "PROFESSIONAL_TAX", BigDecimal.ZERO, false));

    static Input input(BigDecimal basic, int working, BigDecimal payable) {
        return new Input(basic, COMPONENTS, working, payable, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, SETTINGS);
    }

    @Test
    void fullMonthSalary() {
        Result r = PayrollCalculator.calculate(input(new BigDecimal("30000"), 26, new BigDecimal("26")));
        // gross = 30000 + 12000 HRA + 1600 TA; PF on ceiling 15000 = 1800; ESI not applicable above 21000; PT 200
        assertThat(r.gross()).isEqualByComparingTo("43600.00");
        assertThat(r.deductions()).isEqualByComparingTo("2000.00");
        assertThat(r.net()).isEqualByComparingTo("41600.00");
        assertThat(r.lopDays()).isEqualByComparingTo("0");
    }

    @Test
    void lossOfPayProratesBasicAndProratedComponentsOnly() {
        Result r = PayrollCalculator.calculate(input(new BigDecimal("26000"), 26, new BigDecimal("13")));
        assertThat(r.lines()).anySatisfy(l -> { assertThat(l.code()).isEqualTo("BASIC"); assertThat(l.amount()).isEqualByComparingTo("13000.00"); });
        assertThat(r.lines()).anySatisfy(l -> { assertThat(l.code()).isEqualTo("TA"); assertThat(l.amount()).isEqualByComparingTo("1600.00"); });
        assertThat(r.lopDays()).isEqualByComparingTo("13");
    }

    @Test
    void esiAppliesBelowCeiling() {
        Result r = PayrollCalculator.calculate(input(new BigDecimal("10000"), 26, new BigDecimal("26")));
        // gross 10000 + 4000 + 1600 = 15600 -> ESI 0.75% = 117.00, PF 12% of 10000 = 1200, PT 200
        assertThat(r.lines()).anySatisfy(l -> { assertThat(l.code()).isEqualTo("ESI"); assertThat(l.amount()).isEqualByComparingTo("117.00"); });
        assertThat(r.deductions()).isEqualByComparingTo("1517.00");
    }

    @Test
    void rejectsZeroWorkingDays() {
        assertThatThrownBy(() -> PayrollCalculator.calculate(input(new BigDecimal("1"), 0, BigDecimal.ZERO))).isInstanceOf(IllegalArgumentException.class);
    }
}
