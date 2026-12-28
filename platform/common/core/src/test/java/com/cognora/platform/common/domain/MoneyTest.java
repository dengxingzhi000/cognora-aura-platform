package com.cognora.platform.common.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Money 值对象单元测试。
 */
class MoneyTest {

    @Test
    void factoryMethodsScaleAndTreatNullAsZero() {
        assertEquals("0.00", Money.of((BigDecimal) null).toPlainString());
        assertEquals("0.00", Money.of((String) null).toPlainString());
        assertEquals("0.00", Money.of("  ").toPlainString());
        assertEquals("12.35", Money.of("12.345").toPlainString());
        assertEquals("10.00", Money.of(10L).toPlainString());
        assertEquals("2.50", Money.of(2.5).toPlainString());
        assertEquals("0.00", Money.ZERO.getAmount().toPlainString());
    }

    @Test
    void addAndSubtractHandleNullZeroAndValues() {
        Money ten = Money.of("10.00");

        assertSame(ten, ten.add((Money) null));
        assertSame(ten, ten.add(Money.ZERO));
        assertSame(ten, ten.add((BigDecimal) null));
        assertSame(ten, ten.add(BigDecimal.ZERO));
        assertEquals("12.50", ten.add(Money.of("2.50")).toPlainString());
        assertEquals("12.50", ten.add(new BigDecimal("2.50")).toPlainString());

        assertSame(ten, ten.subtract((Money) null));
        assertSame(ten, ten.subtract(Money.ZERO));
        assertSame(ten, ten.subtract((BigDecimal) null));
        assertSame(ten, ten.subtract(BigDecimal.ZERO));
        assertEquals("7.50", ten.subtract(Money.of("2.50")).toPlainString());
        assertEquals("7.50", ten.subtract(new BigDecimal("2.50")).toPlainString());
    }

    @Test
    void multiplyAndDivide() {
        Money ten = Money.of("10.00");

        assertSame(ten, ten.multiply(1));
        assertEquals("30.00", ten.multiply(3).toPlainString());
        assertEquals("0.00", ten.multiply((BigDecimal) null).toPlainString());
        assertEquals("25.00", ten.multiply(new BigDecimal("2.5")).toPlainString());
        assertEquals("3.33", ten.divide(new BigDecimal("3"), RoundingMode.HALF_UP).toPlainString());
    }

    @Test
    void divideRejectsNullAndZeroDivisor() {
        Money ten = Money.of("10.00");

        assertThrows(ArithmeticException.class, () -> ten.divide(null, RoundingMode.HALF_UP));
        assertThrows(ArithmeticException.class, () -> ten.divide(BigDecimal.ZERO, RoundingMode.HALF_UP));
    }

    @Test
    void signAndUnaryOperations() {
        Money positive = Money.of("5.00");
        Money negative = Money.of("-5.00");

        assertTrue(Money.ZERO.isZero());
        assertTrue(positive.isPositive());
        assertFalse(positive.isNegative());
        assertTrue(negative.isNegative());
        assertEquals("5.00", negative.negate().toPlainString());
        assertEquals("5.00", negative.abs().toPlainString());
        assertEquals("-5.00", positive.negate().toPlainString());
    }

    @Test
    void comparisonAndEquality() {
        Money ten = Money.of("10.00");
        Money tenWithTrailingZero = Money.of("10.000");
        Money five = Money.of("5.00");

        assertEquals(1, ten.compareTo(null));
        assertTrue(ten.compareTo(five) > 0);
        assertTrue(ten.isGreaterThan(five));
        assertTrue(five.isLessThan(ten));
        assertTrue(ten.isGreaterThanOrEqual(ten));
        assertEquals(ten, tenWithTrailingZero);
        assertEquals(ten.hashCode(), tenWithTrailingZero.hashCode());
        assertNotEquals(ten, five);
        assertFalse(ten.equals("10.00"));
        assertEquals("¥10.00", ten.toString());
        assertEquals(new BigDecimal("10.00"), ten.toBigDecimal());
    }
}
