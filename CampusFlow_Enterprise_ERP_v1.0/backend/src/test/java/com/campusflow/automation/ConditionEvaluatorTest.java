package com.campusflow.automation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ConditionEvaluatorTest {
    @Test
    void allConditionsMustMatch() {
        var conds = List.<Map<String, Object>>of(Map.of("field", "status", "op", "eq", "value", "ABSENT"), Map.of("field", "consecutive", "op", "gte", "value", 3));
        assertThat(ConditionEvaluator.matches(conds, Map.of("status", "ABSENT", "consecutive", 3))).isTrue();
        assertThat(ConditionEvaluator.matches(conds, Map.of("status", "ABSENT", "consecutive", 2))).isFalse();
        assertThat(ConditionEvaluator.matches(conds, Map.of("status", "LATE", "consecutive", 5))).isFalse();
    }

    @Test
    void operators() {
        assertThat(ConditionEvaluator.test("₹1,500", "gt", 1000)).isTrue();
        assertThat(ConditionEvaluator.test("HOSTEL", "in", List.of("HOSTEL", "TRANSPORT"))).isTrue();
        assertThat(ConditionEvaluator.test("A", "neq", "B")).isTrue();
        assertThat(ConditionEvaluator.test(null, "isEmpty", null)).isTrue();
        assertThat(ConditionEvaluator.test(null, "eq", "x")).isFalse();
        assertThat(ConditionEvaluator.test("abc", "lt", 5)).isFalse();
    }

    @Test
    void noConditionsMeansMatch() {
        assertThat(ConditionEvaluator.matches(null, Map.of())).isTrue();
        assertThat(ConditionEvaluator.matches(List.of(), Map.of())).isTrue();
    }
}
