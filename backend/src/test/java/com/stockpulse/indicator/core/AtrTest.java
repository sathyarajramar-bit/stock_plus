package com.stockpulse.indicator.core;

import static com.stockpulse.indicator.core.IndicatorFixtures.candles;
import static com.stockpulse.indicator.core.IndicatorFixtures.expected;
import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.common.market.Candle;
import java.util.List;
import org.junit.jupiter.api.Test;

class AtrTest {

    @Test
    void averagesTheTrueRangeWildersWay() {
        // "high low close" per day, period 3.
        // True ranges from day 2: 2, 2, 4, 5 (the low 9 is 5 below the previous close 14),
        // 10 (gap: the high 20 is 10 above the previous close 10).
        // Day 4: (2 + 2 + 4) / 3 = 2.6667. Day 5: (2.6667 * 2 + 5) / 3 = 3.4444.
        // Day 6: (3.4444 * 2 + 10) / 3 = 5.6296.
        List<Candle> candles = candles("10 8 9", "11 9 10", "12 10 11", "15 11 14", "14 9 10", "20 18 19");

        assertThat(Atr.calculate(candles, 3)).isEqualTo(expected(null, null, null, "2.6667", "3.4444", "5.6296"));
    }

    @Test
    void trueRangeCountsAnOvernightGap() {
        List<Candle> days = candles("10 8 9", "20 18 19", "5 4 4.5");

        // Gap up: the day's own range is 2, but the high is 11 above the previous close.
        assertThat(Atr.trueRange(days.get(1), days.get(0))).isEqualByComparingTo("11");
        // Gap down: the low is 15 below the previous close.
        assertThat(Atr.trueRange(days.get(2), days.get(1))).isEqualByComparingTo("15");
    }

    @Test
    void trueRangeIsTheDaysRangeWithoutAGap() {
        List<Candle> days = candles("10 8 9", "11 8.5 10");

        assertThat(Atr.trueRange(days.get(1), days.get(0))).isEqualByComparingTo("2.5");
    }

    @Test
    void needsOneDayMoreThanThePeriod() {
        assertThat(Atr.calculate(candles("10 8 9", "11 9 10", "12 10 11"), 3)).containsExactly(null, null, null);
    }

    @Test
    void isNeverNegative() {
        assertThat(Atr.calculate(IndicatorFixtures.wanderingCandles(300), 14).subList(14, 300))
                .allSatisfy(atr -> assertThat(atr).isPositive());
    }
}
