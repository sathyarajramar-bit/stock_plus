package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.util.List;

/**
 * Exponential moving average: an average that gives recent days more weight.
 *
 * <p>Each day moves the average a fixed fraction of the way towards the new
 * value: {@code ema = previous + k * (value - previous)} with
 * {@code k = 2 / (period + 1)}. The first average is the simple mean of the
 * first {@code period} values, the usual way to start the series.
 *
 * <p>Because every value builds on the one before, the result depends on where
 * the history starts. The effect fades quickly: after about three to four times
 * the period it is below a hundredth of a percent of the starting difference.
 */
public final class Ema {

    private Ema() {
    }

    /**
     * @param values oldest first
     * @return one entry per input value, rounded to four decimals; null for the first {@code period - 1} days
     */
    public static List<BigDecimal> calculate(List<BigDecimal> values, int period) {
        return Decimals.round(unrounded(values, period));
    }

    static List<BigDecimal> unrounded(List<BigDecimal> values, int period) {
        Decimals.requirePeriod(period, "period");
        Decimals.requireValues(values);
        List<BigDecimal> result = Decimals.empty(values.size());
        if (values.size() < period) {
            return result;
        }
        BigDecimal weight = BigDecimal.valueOf(2).divide(BigDecimal.valueOf(period + 1L), Decimals.PRECISION);
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < period; i++) {
            sum = sum.add(values.get(i));
        }
        BigDecimal ema = Decimals.divide(sum, period);
        result.set(period - 1, ema);
        for (int i = period; i < values.size(); i++) {
            ema = values.get(i).subtract(ema).multiply(weight, Decimals.PRECISION).add(ema, Decimals.PRECISION);
            result.set(i, ema);
        }
        return result;
    }
}
