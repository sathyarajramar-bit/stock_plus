package com.stockpulse.indicator.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Stochastic oscillator (slow form): where the close lies within the range the
 * price covered over the last {@code lookback} days, from 0 (at the lowest low)
 * to 100 (at the highest high).
 *
 * <ul>
 *   <li>raw %K = 100 * (close - lowest low) / (highest high - lowest low)</li>
 *   <li>%K = simple average of raw %K over {@code smoothing} days</li>
 *   <li>%D = simple average of %K over {@code signalPeriod} days</li>
 * </ul>
 *
 * <p>When the price did not move at all in the window (highest high equals
 * lowest low) the raw value is 50, the neutral middle.
 */
public final class Stochastic {

    private Stochastic() {
    }

    /**
     * @param candles oldest first
     * @return two series with one entry per candle, rounded to four decimals. %K starts on
     *         day {@code lookback + smoothing - 1}, %D {@code signalPeriod - 1} days later.
     */
    public static Result calculate(List<Candle> candles, int lookback, int smoothing, int signalPeriod) {
        Decimals.requirePeriod(lookback, "lookback");
        Decimals.requirePeriod(smoothing, "smoothing");
        Decimals.requirePeriod(signalPeriod, "signalPeriod");
        int size = candles.size();
        int firstRaw = lookback - 1;

        List<BigDecimal> raw = new ArrayList<>();
        for (int i = firstRaw; i < size; i++) {
            BigDecimal highest = candles.get(i).high();
            BigDecimal lowest = candles.get(i).low();
            for (int j = i - lookback + 1; j < i; j++) {
                highest = highest.max(candles.get(j).high());
                lowest = lowest.min(candles.get(j).low());
            }
            BigDecimal range = highest.subtract(lowest);
            raw.add(range.signum() == 0
                    ? Decimals.FIFTY
                    : candles.get(i).close().subtract(lowest).multiply(Decimals.HUNDRED)
                            .divide(range, Decimals.PRECISION));
        }

        List<BigDecimal> smoothed = Sma.unrounded(raw, smoothing);
        List<BigDecimal> k = Decimals.empty(size);
        List<BigDecimal> availableK = new ArrayList<>();
        int firstK = firstRaw + smoothing - 1;
        for (int i = firstK; i < size; i++) {
            BigDecimal value = smoothed.get(i - firstRaw);
            k.set(i, value);
            availableK.add(value);
        }

        List<BigDecimal> signal = Sma.unrounded(availableK, signalPeriod);
        List<BigDecimal> d = Decimals.empty(size);
        for (int i = 0; i < signal.size(); i++) {
            if (signal.get(i) != null) {
                d.set(firstK + i, signal.get(i));
            }
        }
        return new Result(Decimals.round(k), Decimals.round(d));
    }

    public record Result(List<BigDecimal> k, List<BigDecimal> d) {
    }
}
