package com.banking.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Centralises money-formatting rules so every part of the application
 * rounds and displays monetary values consistently.
 *
 * We store money in the database as TEXT (the exact decimal string) and
 * always work with BigDecimal in Java. The SCALE constant (2) means we
 * keep two decimal places, and HALF_UP rounding is the standard
 * "banker's rounding towards positive infinity on a .5".
 */
public final class MoneyUtils {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    private MoneyUtils() { }

    /** Parse a user-supplied string into a BigDecimal with our standard scale. */
    public static BigDecimal parse(String value) {
        return new BigDecimal(value).setScale(SCALE, ROUNDING);
    }

    /** Ensure a BigDecimal has our standard scale. */
    public static BigDecimal normalize(BigDecimal value) {
        return value.setScale(SCALE, ROUNDING);
    }

    /** Format for display: always two decimal places, no scientific notation. */
    public static String format(BigDecimal value) {
        return normalize(value).toPlainString();
    }
}
