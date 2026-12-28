package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.util.List;

/**
 * Bollinger Bands: a moving average with a band above and below it whose width
 * follows volatility. The bands lie a number of standard deviations of the
 * last {@code period} closes away from their simple average.
 *
 * <p>The standard deviation is the population form (divided by {@code period},
 * not {@code period - 1}), as in John Bollinger's definition.
 */
public final class BollingerBands {

    private BollingerBands() {
    }

    /**
     * @param closes     closing prices, oldest first
     * @param multiplier how many standard deviations the bands are from the middle, usually 2
     * @return three series with one entry per input value, rounded to four decimals;
     *         null for the first {@code period - 1} days
     */
    public static Result calculate(List<BigDecimal> closes, int period, BigDecimal multiplier) {
        if (multiplier == null || multiplier.signum() <= 0) {
            throw new IllegalArgumentException("multiplier must be positive");
        }
        List<BigDecimal> middle = Sma.unrounded(closes, period);
        List<BigDecimal> upper = Decimals.empty(closes.size());
        List<BigDecimal> lower = Decimals.empty(closes.size());

        for (int i = period - 1; i < closes.size(); i++) {
            BigDecimal mean = middle.get(i);
            BigDecimal squaredDistances = BigDecimal.ZERO;
            for (int j = i - period + 1; j <= i; j++) {
                BigDecimal distance = closes.get(j).subtract(mean);
                squaredDistances = squaredDistances.add(distance.multiply(distance));
            }
            BigDecimal deviation = Decimals.divide(squaredDistances, period).sqrt(Decimals.PRECISION);
            BigDecimal offset = deviation.multiply(multiplier);
            upper.set(i, mean.add(offset));
            lower.set(i, mean.subtract(offset));
        }
        return new Result(Decimals.round(upper), Decimals.round(middle), Decimals.round(lower));
    }

    public record Result(List<BigDecimal> upper, List<BigDecimal> middle, List<BigDecimal> lower) {
    }
}
