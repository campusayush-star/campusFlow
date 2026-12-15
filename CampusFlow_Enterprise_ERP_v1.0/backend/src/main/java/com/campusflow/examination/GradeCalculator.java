package com.campusflow.examination;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/** Applies a configurable grading scheme (bands by percentage) to a result. */
public final class GradeCalculator {
    private GradeCalculator() {}

    public record Band(BigDecimal min, BigDecimal max, String grade, BigDecimal gradePoint) {}
    public record Grade(String grade, BigDecimal gradePoint) {}

    public static BigDecimal percentage(BigDecimal obtained, BigDecimal max) {
        if (max == null || max.signum() == 0) return BigDecimal.ZERO.setScale(2);
        return obtained.multiply(BigDecimal.valueOf(100)).divide(max, 2, RoundingMode.HALF_UP);
    }

    public static Grade grade(BigDecimal pct, List<Band> bands) {
        return bands.stream().sorted(Comparator.comparing(Band::min).reversed())
                .filter(b -> pct.compareTo(b.min()) >= 0)
                .findFirst().map(b -> new Grade(b.grade(), b.gradePoint()))
                .orElse(new Grade("—", BigDecimal.ZERO));
    }
}
