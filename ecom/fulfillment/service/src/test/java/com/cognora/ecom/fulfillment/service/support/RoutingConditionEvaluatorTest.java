package com.cognora.ecom.fulfillment.service.support;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutingConditionEvaluatorTest {

    @Test
    void emptyConditionsMatchEverything() {
        assertTrue(RoutingConditionEvaluator.matches(null, Map.of("province", "GD")));
        assertTrue(RoutingConditionEvaluator.matches(Map.of(), Map.of("province", "GD")));
    }

    @Test
    void scalarConditionRequiresEqualContextValue() {
        Map<String, Object> conditions = Map.of("province", "GD");

        assertTrue(RoutingConditionEvaluator.matches(conditions, Map.of("province", "GD")));
        assertFalse(RoutingConditionEvaluator.matches(conditions, Map.of("province", "SH")));
    }

    @Test
    void numericConditionsCompareAsNumbers() {
        Map<String, Object> conditions = Map.of("amount", Map.of("gte", 100));

        assertTrue(RoutingConditionEvaluator.matches(conditions, Map.of("amount", 100)));
        assertTrue(RoutingConditionEvaluator.matches(conditions, Map.of("amount", "150.50")));
        assertFalse(RoutingConditionEvaluator.matches(conditions, Map.of("amount", 99.99)));
    }

    @Test
    void inAndContainsOperatorsAreSupported() {
        Map<String, Object> inConditions = Map.of("channel", Map.of("in", List.of("APP", "WEB")));
        assertTrue(RoutingConditionEvaluator.matches(inConditions, Map.of("channel", "APP")));
        assertFalse(RoutingConditionEvaluator.matches(inConditions, Map.of("channel", "MINI")));

        Map<String, Object> containsConditions = Map.of("tags", Map.of("contains", "cold-chain"));
        assertTrue(RoutingConditionEvaluator.matches(containsConditions,
                Map.of("tags", List.of("cold-chain", "fragile"))));
        assertTrue(RoutingConditionEvaluator.matches(containsConditions,
                Map.of("tags", "cold-chain,fragile")));
    }

    @Test
    void allAndAnyGroupsCompose() {
        Map<String, Object> conditions = Map.of(
                "all", List.of(Map.of("province", "GD"), Map.of("stock", Map.of("gt", 0))),
                "any", List.of(Map.of("vip", true), Map.of("channel", "APP")));

        assertTrue(RoutingConditionEvaluator.matches(conditions,
                Map.of("province", "GD", "stock", 5, "vip", true)));
        assertTrue(RoutingConditionEvaluator.matches(conditions,
                Map.of("province", "GD", "stock", 5, "channel", "APP", "vip", false)));
        assertFalse(RoutingConditionEvaluator.matches(conditions,
                Map.of("province", "GD", "stock", 5, "vip", false, "channel", "WEB")));
        assertFalse(RoutingConditionEvaluator.matches(conditions,
                Map.of("province", "SH", "stock", 5, "vip", true)));
    }

    @Test
    void missingContextFieldDoesNotMatch() {
        assertFalse(RoutingConditionEvaluator.matches(
                Map.of("province", "GD"), Map.of()));
        assertFalse(RoutingConditionEvaluator.matches(
                Map.of("amount", Map.of("gte", 1)), Map.of()));
    }

    @Test
    void existsOperatorDistinguishesMissingFields() {
        assertTrue(RoutingConditionEvaluator.matches(
                Map.of("remark", Map.of("exists", false)), Map.of()));
        assertFalse(RoutingConditionEvaluator.matches(
                Map.of("remark", Map.of("exists", false)), Map.of("remark", "x")));
        assertTrue(RoutingConditionEvaluator.matches(
                Map.of("remark", Map.of("exists", true)), Map.of("remark", "x")));
    }

    @Test
    void unsupportedOperatorFailsClosed() {
        assertFalse(RoutingConditionEvaluator.matches(
                Map.of("amount", Map.of("between", List.of(1, 10))), Map.of("amount", 5)));
    }
}
