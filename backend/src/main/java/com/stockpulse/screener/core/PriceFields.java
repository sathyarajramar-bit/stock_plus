package com.stockpulse.screener.core;

import com.stockpulse.common.market.Candle;
import com.stockpulse.stock.core.QuoteCalculator;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The fields that come straight from a stock's candles, as opposed to its stored indicators. */
public final class PriceFields {

    private PriceFields() {
    }

    /**
     * The price fields of one day.
     *
     * <p>A high or low over a window covers the days <em>before</em> the day, never the day itself:
     * "the close crossed above the 20-day high" would otherwise compare the day with a level it
     * has just set. The field is left out when fewer earlier candles are given than the window needs.
     *
     * @param candles oldest first
     * @param index   the day to describe; only candles up to this index are read
     */
    public static Map<ScreenField, BigDecimal> at(List<Candle> candles, int index) {
        Candle day = candles.get(index);
        Map<ScreenField, BigDecimal> values = new EnumMap<>(ScreenField.class);
        values.put(ScreenField.CLOSE, day.close());
        values.put(ScreenField.OPEN, day.open());
        values.put(ScreenField.HIGH, day.high());
        values.put(ScreenField.LOW, day.low());
        values.put(ScreenField.VOLUME, BigDecimal.valueOf(day.volume()));
        if (index > 0) {
            BigDecimal change = QuoteCalculator.changePercent(day.close(), candles.get(index - 1).close());
            if (change != null) {
                values.put(ScreenField.CHANGE_PERCENT, change);
            }
        }
        for (ScreenField field : ScreenField.values()) {
            int window = field.priorDays();
            if (window > 0 && index >= window) {
                values.put(field, extreme(candles, index - window, index, isHigh(field)));
            }
        }
        return values;
    }

    /** The longest window among the given fields, in trading days before the day; 0 when none has one. */
    public static int longestWindow(Iterable<ScreenField> fields) {
        int longest = 0;
        for (ScreenField field : fields) {
            longest = Math.max(longest, field.priorDays());
        }
        return longest;
    }

    private static boolean isHigh(ScreenField field) {
        return field == ScreenField.HIGHEST_HIGH_20 || field == ScreenField.HIGHEST_HIGH_50
                || field == ScreenField.HIGHEST_HIGH_250;
    }

    /** @param to exclusive */
    private static BigDecimal extreme(List<Candle> candles, int from, int to, boolean highest) {
        BigDecimal result = null;
        for (int i = from; i < to; i++) {
            BigDecimal candidate = highest ? candles.get(i).high() : candles.get(i).low();
            if (result == null || (highest ? candidate.compareTo(result) > 0 : candidate.compareTo(result) < 0)) {
                result = candidate;
            }
        }
        return result;
    }
}
