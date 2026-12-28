package com.stockpulse.indicator.core;

import static com.stockpulse.indicator.core.IndicatorFixtures.candles;
import static com.stockpulse.indicator.core.IndicatorFixtures.expected;
import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class StochasticTest {

    @Test
    void placesTheCloseWithinTheRecentRangeAndSmoothsItTwice() {
        // "high low close" per day; lookback 3, smoothing 2, signal 2.
        // Day 3: highest 12, lowest 8, close 12 -> raw 100.
        // Day 4: highest 13, lowest 9, close 11 -> raw 100 * 2 / 4 = 50.
        // Day 5: highest 13, lowest 9, close 10 -> raw 25.
        // %K = mean of two raw values: day 4 = 75, day 5 = 37.5. %D = mean of two %K: day 5 = 56.25.
        List<Candle> candles = candles("10 8 9", "11 9 10", "12 10 12", "13 11 11", "12 9 10");

        Stochastic.Result result = Stochastic.calculate(candles, 3, 2, 2);

        assertThat(result.k()).isEqualTo(expected(null, null, null, "75", "37.5"));
        assertThat(result.d()).isEqualTo(expected(null, null, null, null, "56.25"));
    }

    @Test
    void withoutSmoothingKIsTheRawValue() {
        List<Candle> candles = candles("10 8 9", "11 9 10", "12 10 12", "13 11 11", "12 9 10");

        assertThat(Stochastic.calculate(candles, 3, 1, 1).k()).isEqualTo(expected(null, null, "100", "50", "25"));
    }

    @Test
    void isFiftyWhenThePriceDidNotMoveInTheWindow() {
        List<Candle> flat = candles("10 10 10", "10 10 10", "10 10 10");

        assertThat(Stochastic.calculate(flat, 3, 1, 1).k().get(2)).isEqualByComparingTo("50");
    }

    @Test
    void standardSettingsStartOnDay16AndDay18() {
        Stochastic.Result result = Stochastic.calculate(IndicatorFixtures.wanderingCandles(40), 14, 3, 3);

        assertThat(result.k().subList(0, 15)).containsOnlyNulls();
        assertThat(result.k().subList(15, 40)).doesNotContainNull();
        assertThat(result.d().subList(0, 17)).containsOnlyNulls();
        assertThat(result.d().subList(17, 40)).doesNotContainNull();
    }

    @Test
    void staysBetweenZeroAndHundred() {
        Stochastic.Result result = Stochastic.calculate(IndicatorFixtures.wanderingCandles(300), 14, 3, 3);

        assertThat(result.k().subList(15, 300))
                .allSatisfy(k -> assertThat(k).isBetween(BigDecimal.ZERO, new BigDecimal("100")));
        assertThat(result.d().subList(17, 300))
                .allSatisfy(d -> assertThat(d).isBetween(BigDecimal.ZERO, new BigDecimal("100")));
    }
}
