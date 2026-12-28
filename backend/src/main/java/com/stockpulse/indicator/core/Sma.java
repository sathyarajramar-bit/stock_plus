package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.util.List;

/**
 * Simple moving average: the plain mean of the last {@code period} values.
 * Every day in the window counts the same.
 */
public final class Sma {

    private Sma() {
    }

    /**
     * @param values oldest first
     * @return one entry per input value, rounded to four decimals; null for the
     *         first {@code period - 1} days, where the window is not full yet
     */
    public static List<BigDecimal> calculate(List<BigDecimal> values, int period) {
        return Decimals.round(unrounded(values, period));
    }

    static List<BigDecimal> unrounded(List<BigDecimal> values, int period) {
        Decimals.requirePeriod(period, "period");
        Decimals.requireValues(values);
        List<BigDecimal> result = Decimals.empty(values.size());
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < values.size(); i++) {
            sum = sum.add(values.get(i));
            if (i >= period) {
                sum = sum.subtract(values.get(i - period));
            }
            if (i >= period - 1) {
                result.set(i, Decimals.divide(sum, period));
            }
        }
        return result;
    }
}
