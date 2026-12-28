package com.stockpulse.stock.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Price-change arithmetic, kept exact with BigDecimal. */
public final class QuoteCalculator {

    private static final int PERCENT_SCALE = 2;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private QuoteCalculator() {
    }

    /** Absolute change from the previous close, or null when there is no previous close. */
    public static BigDecimal change(BigDecimal close, BigDecimal previousClose) {
        return previousClose == null ? null : close.subtract(previousClose);
    }

    /**
     * Change from the previous close in percent, rounded half-up to two decimals.
     * Null when there is no previous close to compare with.
     */
    public static BigDecimal changePercent(BigDecimal close, BigDecimal previousClose) {
        if (previousClose == null || previousClose.signum() == 0) {
            return null;
        }
        return close.subtract(previousClose)
                .multiply(HUNDRED)
                .divide(previousClose, PERCENT_SCALE, RoundingMode.HALF_UP);
    }
}
