package com.campusflow.examination;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusflow.examination.GradeCalculator.Band;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class GradeCalculatorTest {
    static final List<Band> BANDS = List.of(
            new Band(new BigDecimal("91"), new BigDecimal("100"), "A1", new BigDecimal("10")),
            new Band(new BigDecimal("81"), new BigDecimal("90.99"), "A2", new BigDecimal("9")),
            new Band(new BigDecimal("33"), new BigDecimal("80.99"), "C", new BigDecimal("5")),
            new Band(BigDecimal.ZERO, new BigDecimal("32.99"), "E", BigDecimal.ZERO));

    @Test
    void percentageRoundsToTwoPlacesAndHandlesZeroMax() {
        assertThat(GradeCalculator.percentage(new BigDecimal("67"), new BigDecimal("80"))).isEqualByComparingTo("83.75");
        assertThat(GradeCalculator.percentage(new BigDecimal("5"), BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void picksHighestBandWhoseMinimumIsMet() {
        assertThat(GradeCalculator.grade(new BigDecimal("91"), BANDS).grade()).isEqualTo("A1");
        assertThat(GradeCalculator.grade(new BigDecimal("90.99"), BANDS).grade()).isEqualTo("A2");
        assertThat(GradeCalculator.grade(new BigDecimal("33"), BANDS).grade()).isEqualTo("C");
        assertThat(GradeCalculator.grade(new BigDecimal("12"), BANDS).grade()).isEqualTo("E");
    }
}
