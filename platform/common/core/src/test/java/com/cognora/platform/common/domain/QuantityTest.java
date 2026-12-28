package com.cognora.platform.common.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Quantity 值对象单元测试。
 */
class QuantityTest {

    @Test
    void factoryMethodsAndNegativeRejection() {
        assertEquals(0, Quantity.ZERO.getValue());
        assertEquals(1, Quantity.ONE.getValue());
        assertEquals(5, Quantity.of(5).getValue());
        assertEquals(0, Quantity.ofNullable(null).getValue());
        assertEquals(7, Quantity.ofNullable(7).getValue());
        assertEquals(0, Quantity.ofDecimal(null).getValue());
        assertEquals(0, Quantity.ofDecimal(BigDecimal.ZERO).getValue());
        assertEquals(0, Quantity.ofDecimal(new BigDecimal("-1")).getValue());
        assertEquals(3, Quantity.ofDecimal(new BigDecimal("2.1")).getValue());
        assertThrows(IllegalArgumentException.class, () -> Quantity.of(-1));
    }

    @Test
    void addAndSubtract() {
        Quantity five = Quantity.of(5);

        assertSame(five, five.add((Quantity) null));
        assertSame(five, five.add(Quantity.ZERO));
        assertEquals(8, five.add(Quantity.of(3)).getValue());
        assertSame(five, five.add(0));
        assertEquals(8, five.add(3).getValue());

        assertSame(five, five.subtract((Quantity) null));
        assertSame(five, five.subtract(Quantity.ZERO));
        assertEquals(2, five.subtract(Quantity.of(3)).getValue());
        assertEquals(2, five.subtract(3).getValue());
        assertThrows(ArithmeticException.class, () -> five.subtract(Quantity.of(6)));
        assertThrows(ArithmeticException.class, () -> five.subtract(6));
    }

    @Test
    void multiplyAndPredicates() {
        Quantity five = Quantity.of(5);

        assertSame(five, five.multiply(1));
        assertEquals(15, five.multiply(3).getValue());
        assertTrue(five.isPositive());
        assertFalse(Quantity.ZERO.isPositive());
        assertTrue(Quantity.ZERO.isZero());
    }

    @Test
    void comparisonEqualityAndConversion() {
        Quantity five = Quantity.of(5);
        Quantity three = Quantity.of(3);

        assertEquals(1, five.compareTo(null));
        assertTrue(five.compareTo(three) > 0);
        assertTrue(five.isGreaterThan(three));
        assertTrue(three.isLessThan(five));
        assertTrue(five.isGreaterThanOrEqual(five));
        assertEquals(five, Quantity.of(5));
        assertEquals(five.hashCode(), Quantity.of(5).hashCode());
        assertNotEquals(five, three);
        assertFalse(five.equals("5"));
        assertEquals(5, five.toInt());
        assertEquals(Integer.valueOf(5), five.toInteger());
        assertEquals("5", five.toString());
    }
}
