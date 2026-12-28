package com.stockpulse.indicator.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Short ways to write test data and expected results. */
final class IndicatorFixtures {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 1, 1);

    private IndicatorFixtures() {
    }

    static List<BigDecimal> values(String... numbers) {
        return Arrays.stream(numbers).map(BigDecimal::new).toList();
    }

    /** Expected results at four decimals; null marks a day without a value. */
    static List<BigDecimal> expected(String... numbers) {
        List<BigDecimal> result = new ArrayList<>();
        for (String number : numbers) {
            result.add(number == null ? null : new BigDecimal(number).setScale(4));
        }
        return result;
    }

    /** Candles on consecutive days from "high low close" triples; the open equals the close. */
    static List<Candle> candles(String... highLowClose) {
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < highLowClose.length; i++) {
            String[] parts = highLowClose[i].trim().split("\\s+");
            BigDecimal close = new BigDecimal(parts[2]);
            candles.add(new Candle(FIRST_DAY.plusDays(i), close, new BigDecimal(parts[0]), new BigDecimal(parts[1]),
                    close, 1_000L * (i + 1)));
        }
        return candles;
    }

    /** A reproducible, irregular price series for tests of general properties. */
    static List<Candle> wanderingCandles(int days) {
        List<Candle> candles = new ArrayList<>();
        double close = 500;
        for (int i = 0; i < days; i++) {
            double open = close;
            close = Math.max(50, close * (1 + 0.03 * Math.sin(i * 1.7) + 0.02 * Math.cos(i * 0.31)));
            double high = Math.max(open, close) * 1.01;
            double low = Math.min(open, close) * 0.99;
            candles.add(new Candle(FIRST_DAY.plusDays(i), price(open), price(high), price(low), price(close),
                    100_000L + (i * 7919L) % 50_000));
        }
        return candles;
    }

    private static BigDecimal price(double value) {
        return BigDecimal.valueOf(Math.round(value * 100), 2);
    }
}
