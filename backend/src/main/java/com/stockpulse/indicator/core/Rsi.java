package com.stockpulse.indicator.core;

import java.math.BigDecimal;
import java.util.List;

/**
 * Relative Strength Index, as defined by J. Welles Wilder: compares the size of
 * recent rises with the size of recent falls on a scale from 0 to 100.
 *
 * <p>{@code RSI = 100 - 100 / (1 + averageGain / averageLoss)}. The first
 * averages are the simple means of the first {@code period} daily changes;
 * after that each is smoothed Wilder's way,
 * {@code average = (previous * (period - 1) + today) / period}.
 *
 * <p>Edge cases: with no losses in the window the RSI is 100, with no gains it
 * is 0, and when the price has not moved at all it is 50, the neutral middle.
 */
public final class Rsi {

    private Rsi() {
    }

    /**
     * @param closes closing prices, oldest first
     * @return one entry per input value, rounded to four decimals; null for the
     *         first {@code period} days (a change needs a previous day)
     */
    public static List<BigDecimal> calculate(List<BigDecimal> closes, int period) {
        Decimals.requirePeriod(period, "period");
        Decimals.requireValues(closes);
        List<BigDecimal> result = Decimals.empty(closes.size());
        if (closes.size() <= period) {
            return Decimals.round(result);
        }
        BigDecimal gainSum = BigDecimal.ZERO;
        BigDecimal lossSum = BigDecimal.ZERO;
        for (int i = 1; i <= period; i++) {
            BigDecimal change = closes.get(i).subtract(closes.get(i - 1));
            gainSum = gainSum.add(change.max(BigDecimal.ZERO));
            lossSum = lossSum.add(change.negate().max(BigDecimal.ZERO));
        }
        BigDecimal averageGain = Decimals.divide(gainSum, period);
        BigDecimal averageLoss = Decimals.divide(lossSum, period);
        result.set(period, rsi(averageGain, averageLoss));

        BigDecimal carried = BigDecimal.valueOf(period - 1L);
        for (int i = period + 1; i < closes.size(); i++) {
            BigDecimal change = closes.get(i).subtract(closes.get(i - 1));
            BigDecimal gain = change.max(BigDecimal.ZERO);
            BigDecimal loss = change.negate().max(BigDecimal.ZERO);
            averageGain = Decimals.divide(averageGain.multiply(carried).add(gain), period);
            averageLoss = Decimals.divide(averageLoss.multiply(carried).add(loss), period);
            result.set(i, rsi(averageGain, averageLoss));
        }
        return Decimals.round(result);
    }

    private static BigDecimal rsi(BigDecimal averageGain, BigDecimal averageLoss) {
        if (averageLoss.signum() == 0) {
            return averageGain.signum() == 0 ? Decimals.FIFTY : Decimals.HUNDRED;
        }
        BigDecimal relativeStrength = averageGain.divide(averageLoss, Decimals.PRECISION);
        return Decimals.HUNDRED.subtract(
                Decimals.HUNDRED.divide(BigDecimal.ONE.add(relativeStrength), Decimals.PRECISION));
    }
}
