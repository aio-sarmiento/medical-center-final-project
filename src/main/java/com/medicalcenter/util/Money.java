package com.medicalcenter.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers. All amounts are BigDecimal, never double, so cents add up exactly. */
public final class Money {

    private Money() {
    }

    /** Rounds to cents, e.g. 108 becomes 108.00. */
    public static BigDecimal cents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /** Formats for display, e.g. "€108.00" or "-€20.00". */
    public static String format(BigDecimal amount) {
        BigDecimal value = cents(amount);
        return (value.signum() < 0 ? "-€" : "€") + value.abs().toPlainString();
    }
}
