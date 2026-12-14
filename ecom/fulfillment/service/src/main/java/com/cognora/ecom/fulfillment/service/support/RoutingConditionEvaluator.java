package com.cognora.ecom.fulfillment.service.support;

import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/**
 * 仓库路由规则条件求值器。
 *
 * <p>{@code ful_routing_rule.conditions_json} 支持三种写法，均按「条件全部满足」求值：</p>
 * <ul>
 *   <li>标量等价：{@code {"province": "GD"}}，上下文值与之相等即命中；</li>
 *   <li>操作符：{@code {"amount": {"gte": 100}, "channel": {"in": ["APP", "WEB"]}}}；</li>
 *   <li>组合：{@code {"all": [{...}, {...}], "any": [{...}, {...}]}}，可与普通字段混写。</li>
 * </ul>
 *
 * <p>支持的操作符：{@code eq/ne/gt/gte/lt/lte/in/nin/contains/exists}。
 * 缺省字段（上下文中没有该键）一律视为不命中，只有 {@code exists:false} 例外，
 * 避免把未知数据误路由到某个仓库。数字按 {@link BigDecimal} 比较，
 * 其余按字符串（忽略首尾空白）比较。</p>
 */
@Slf4j
public final class RoutingConditionEvaluator {

    private static final String ALL = "all";
    private static final String ANY = "any";

    private RoutingConditionEvaluator() {
    }

    /**
     * @param conditions 规则条件；{@code null} 或空 Map 视为无条件命中
     * @param context    试算上下文；{@code null} 视为空上下文
     * @return 条件是否全部满足
     */
    public static boolean matches(Map<String, Object> conditions, Map<String, Object> context) {
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }
        Map<String, Object> safeContext = context == null ? Map.of() : context;
        for (Map.Entry<String, Object> entry : conditions.entrySet()) {
            if (!matchesEntry(entry.getKey(), entry.getValue(), safeContext)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesEntry(String key, Object expected, Map<String, Object> context) {
        if (ALL.equals(key)) {
            return matchesGroup(expected, context, true);
        }
        if (ANY.equals(key)) {
            return matchesGroup(expected, context, false);
        }
        if (expected instanceof Map<?, ?> operators) {
            return matchesOperators(context.get(key), containsKey(context, key), operators);
        }
        if (!context.containsKey(key)) {
            return false;
        }
        return equalsValue(context.get(key), expected);
    }

    @SuppressWarnings("unchecked")
    private static boolean matchesGroup(Object group, Map<String, Object> context, boolean requireAll) {
        if (!(group instanceof Collection<?> members) || members.isEmpty()) {
            // 空组合没有可判定的条件：all 视为无条件满足，any 视为不满足。
            return requireAll;
        }
        for (Object member : members) {
            if (!(member instanceof Map<?, ?>)) {
                return false;
            }
            boolean matched = matches((Map<String, Object>) member, context);
            if (requireAll && !matched) {
                return false;
            }
            if (!requireAll && matched) {
                return true;
            }
        }
        return requireAll;
    }

    private static boolean matchesOperators(Object actual, boolean present, Map<?, ?> operators) {
        if (operators.isEmpty()) {
            return false;
        }
        for (Map.Entry<?, ?> entry : operators.entrySet()) {
            String operator = String.valueOf(entry.getKey());
            Object expected = entry.getValue();
            if (!matchesOperator(operator, actual, present, expected)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesOperator(String operator, Object actual, boolean present, Object expected) {
        if ("exists".equals(operator)) {
            boolean shouldExist = !(expected instanceof Boolean flag) || flag;
            return present == shouldExist;
        }
        if (!present) {
            return false;
        }
        return switch (operator) {
            case "eq" -> equalsValue(actual, expected);
            case "ne" -> !equalsValue(actual, expected);
            case "gt" -> compareValues(actual, expected) > 0;
            case "gte" -> compareValues(actual, expected) >= 0;
            case "lt" -> compareValues(actual, expected) < 0;
            case "lte" -> compareValues(actual, expected) <= 0;
            case "in" -> isIn(actual, expected);
            case "nin" -> !isIn(actual, expected);
            case "contains" -> contains(actual, expected);
            default -> {
                log.debug("Unsupported routing condition operator: {}", operator);
                yield false;
            }
        };
    }

    private static boolean isIn(Object actual, Object expected) {
        if (expected instanceof Collection<?> candidates) {
            return candidates.stream().anyMatch(candidate -> equalsValue(actual, candidate));
        }
        if (expected instanceof Object[] candidates) {
            return java.util.Arrays.stream(candidates).anyMatch(candidate -> equalsValue(actual, candidate));
        }
        return equalsValue(actual, expected);
    }

    private static boolean contains(Object actual, Object expected) {
        if (actual == null) {
            return false;
        }
        if (actual instanceof Collection<?> values) {
            return values.stream().anyMatch(value -> equalsValue(value, expected));
        }
        return String.valueOf(actual).contains(String.valueOf(expected));
    }

    private static boolean equalsValue(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return actual == expected;
        }
        BigDecimal left = toDecimal(actual);
        BigDecimal right = toDecimal(expected);
        if (left != null && right != null) {
            return left.compareTo(right) == 0;
        }
        if (actual instanceof Boolean || expected instanceof Boolean) {
            return String.valueOf(actual).trim().equalsIgnoreCase(String.valueOf(expected).trim());
        }
        return String.valueOf(actual).trim().equals(String.valueOf(expected).trim());
    }

    /**
     * 数值比较；任一侧不是数字时退化为字符串比较，避免抛异常打断规则试算。
     */
    private static int compareValues(Object actual, Object expected) {
        BigDecimal left = toDecimal(actual);
        BigDecimal right = toDecimal(expected);
        if (left != null && right != null) {
            return left.compareTo(right);
        }
        return String.valueOf(actual).compareTo(String.valueOf(expected));
    }

    private static BigDecimal toDecimal(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value instanceof String text) {
            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean containsKey(Map<String, Object> context, String key) {
        return context.containsKey(key) && context.get(key) != null;
    }
}
