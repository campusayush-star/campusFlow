package com.campusflow.automation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Evaluates simple declarative conditions: [{field, op, value}] combined with AND. */
public final class ConditionEvaluator {
    private ConditionEvaluator() {}

    public static boolean matches(List<Map<String, Object>> conditions, Map<String, Object> vars) {
        if (conditions == null) return true;
        for (Map<String, Object> c : conditions) {
            Object actual = vars.get(String.valueOf(c.get("field")));
            Object expected = c.get("value");
            String op = String.valueOf(c.getOrDefault("op", "eq"));
            if (!test(actual, op, expected)) return false;
        }
        return true;
    }

    static boolean test(Object actual, String op, Object expected) {
        if (actual == null) return "isEmpty".equals(op);
        switch (op) {
            case "eq": return Objects.equals(String.valueOf(actual), String.valueOf(expected));
            case "neq": return !Objects.equals(String.valueOf(actual), String.valueOf(expected));
            case "in": return expected instanceof List<?> l && l.stream().map(String::valueOf).anyMatch(String.valueOf(actual)::equals);
            case "isEmpty": return String.valueOf(actual).isBlank();
            default: break;
        }
        BigDecimal a = num(actual), e = num(expected);
        if (a == null || e == null) return false;
        int cmp = a.compareTo(e);
        return switch (op) {
            case "gt" -> cmp > 0;
            case "gte" -> cmp >= 0;
            case "lt" -> cmp < 0;
            case "lte" -> cmp <= 0;
            default -> false;
        };
    }

    private static BigDecimal num(Object o) {
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return new BigDecimal(n.toString());
        try { return new BigDecimal(String.valueOf(o).replaceAll("[^0-9.\\-]", "")); } catch (NumberFormatException ex) { return null; }
    }
}
