package com.stockpulse.indicator.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.util.List;

/**
 * Average True Range (Wilder): how far the price typically moves in a day, in
 * rupees. It measures volatility only and says nothing about direction.
 *
 * <p>The true range of a day is the largest of: high - low, |high - previous
 * close|, |low - previous close|. Using the previous close makes an overnight
 * gap count as movement. The first ATR is the simple mean of the first
 * {@code period} true ranges; after that
 * {@code atr = (previous * (period - 1) + trueRange) / period}.
 */
public final class Atr {

    private Atr() {
    }

    /**
     * @param candles oldest first
     * @return one entry per candle, rounded to four decimals; null for the first
     *         {@code period} days (the first day has no previous close)
     */
    public static List<BigDecimal> calculate(List<Candle> candles, int period) {
        Decimals.requirePeriod(period, "period");
        List<BigDecimal> result = Decimals.empty(candles.size());
        if (candles.size() <= period) {
            return Decimals.round(result);
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 1; i <= period; i++) {
            sum = sum.add(trueRange(candles.get(i), candles.get(i - 1)));
        }
        BigDecimal atr = Decimals.divide(sum, period);
        result.set(period, atr);

        BigDecimal carried = BigDecimal.valueOf(period - 1L);
        for (int i = period + 1; i < candles.size(); i++) {
            atr = Decimals.divide(atr.multiply(carried).add(trueRange(candles.get(i), candles.get(i - 1))), period);
            result.set(i, atr);
        }
        return Decimals.round(result);
    }

    static BigDecimal trueRange(Candle today, Candle previous) {
        BigDecimal range = today.high().subtract(today.low());
        BigDecimal gapUp = today.high().subtract(previous.close()).abs();
        BigDecimal gapDown = today.low().subtract(previous.close()).abs();
        return range.max(gapUp).max(gapDown);
    }
}
