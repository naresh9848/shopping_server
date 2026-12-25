package com.ecommerce.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers. All monetary amounts are stored with scale 2, HALF_UP rounding. */
public final class Money {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private Money() {
    }

    public static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal sum(BigDecimal a, BigDecimal b) {
        return scale(nullToZero(a).add(nullToZero(b)));
    }

    public static BigDecimal subtract(BigDecimal a, BigDecimal b) {
        return scale(nullToZero(a).subtract(nullToZero(b)));
    }

    public static BigDecimal multiply(BigDecimal value, int quantity) {
        return scale(nullToZero(value).multiply(BigDecimal.valueOf(quantity)));
    }

    public static BigDecimal percent(BigDecimal base, BigDecimal percentage) {
        if (base == null || percentage == null) {
            return ZERO;
        }
        return scale(base.multiply(percentage).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
    }

    public static BigDecimal nullToZero(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    public static BigDecimal min(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    public static BigDecimal max(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) >= 0 ? a : b;
    }
}
