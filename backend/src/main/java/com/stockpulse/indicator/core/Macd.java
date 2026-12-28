package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Moving Average Convergence Divergence: the distance between a fast and a slow
 * exponential average of the closing price, which shows whether short-term
 * momentum is running ahead of or behind the longer trend.
 *
 * <ul>
 *   <li>MACD line = EMA(fast) - EMA(slow)</li>
 *   <li>signal line = EMA(signal period) of the MACD line</li>
 *   <li>histogram = MACD line - signal line</li>
 * </ul>
 */
public final class Macd {

    private Macd() {
    }

    /**
     * @param closes closing prices, oldest first
     * @return three series with one entry per input value, rounded to four decimals. The MACD
     *         line starts on day {@code slowPeriod}; signal and histogram start
     *         {@code signalPeriod - 1} days later. Earlier entries are null.
     */
    public static Result calculate(List<BigDecimal> closes, int fastPeriod, int slowPeriod, int signalPeriod) {
        Decimals.requirePeriod(fastPeriod, "fastPeriod");
        Decimals.requirePeriod(signalPeriod, "signalPeriod");
        if (slowPeriod <= fastPeriod) {
            throw new IllegalArgumentException("slowPeriod must be greater than fastPeriod");
        }
        List<BigDecimal> fast = Ema.unrounded(closes, fastPeriod);
        List<BigDecimal> slow = Ema.unrounded(closes, slowPeriod);

        int size = closes.size();
        int firstMacd = slowPeriod - 1;
        List<BigDecimal> macd = Decimals.empty(size);
        List<BigDecimal> available = new ArrayList<>();
        for (int i = firstMacd; i < size; i++) {
            BigDecimal value = fast.get(i).subtract(slow.get(i));
            macd.set(i, value);
            available.add(value);
        }

        List<BigDecimal> signalOfAvailable = Ema.unrounded(available, signalPeriod);
        List<BigDecimal> signal = Decimals.empty(size);
        List<BigDecimal> histogram = Decimals.empty(size);
        for (int i = 0; i < signalOfAvailable.size(); i++) {
            BigDecimal value = signalOfAvailable.get(i);
            if (value != null) {
                signal.set(firstMacd + i, value);
                histogram.set(firstMacd + i, macd.get(firstMacd + i).subtract(value));
            }
        }
        return new Result(Decimals.round(macd), Decimals.round(signal), Decimals.round(histogram));
    }

    public record Result(List<BigDecimal> macd, List<BigDecimal> signal, List<BigDecimal> histogram) {
    }
}
