package com.payflow;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

// "Мина №1" from the spec: money must never be double/float. This test proves why.
class MoneyPrecisionDemoTest {

    @Test
    void doubleArithmeticLosesPrecision() {
        double a = 0.1;
        double b = 0.2;

        // 0.1 and 0.2 have no exact binary floating-point representation, so their
        // sum is 0.30000000000000004, not 0.3. In a ledger, errors like this
        // accumulate across thousands of operations.
        assertNotEquals(0.3, a + b);
    }

    @Test
    void bigDecimalArithmeticIsExact() {
        BigDecimal a = new BigDecimal("0.1");
        BigDecimal b = new BigDecimal("0.2");

        // BigDecimal built from a String stores the decimal digits exactly, so the
        // addition is exact too. Never use equals() to compare BigDecimal values —
        // it also checks scale (2.0 and 2.00 are equal() = false) — use compareTo().
        assertEquals(0, a.add(b).compareTo(new BigDecimal("0.3")));
    }
}
