package com.stockpulse.indicator.core;

import static com.stockpulse.indicator.core.IndicatorFixtures.expected;
import static com.stockpulse.indicator.core.IndicatorFixtures.values;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RsiTest {

    @Test
    void followsWildersSmoothing() {
        // Changes: +1, +1, -1, +2, -1. Period 3.
        // Day 4: avg gain (1 + 1 + 0) / 3 = 2/3, avg loss 1/3, RS = 2, RSI = 100 - 100/3 = 66.6667.
        // Day 5: gain (2/3 * 2 + 2) / 3 = 10/9, loss (1/3 * 2 + 0) / 3 = 2/9, RS = 5, RSI = 100 - 100/6 = 83.3333.
        // Day 6: gain (10/9 * 2 + 0) / 3 = 20/27, loss (2/9 * 2 + 1) / 3 = 13/27, RS = 20/13,
        //        RSI = 100 - 1300/33 = 60.6061.
        assertThat(Rsi.calculate(values("10", "11", "12", "11", "13", "12"), 3))
                .isEqualTo(expected(null, null, null, "66.6667", "83.3333", "60.6061"));
    }

    @Test
    void isHundredWhenThePriceOnlyRose() {
        assertThat(Rsi.calculate(values("1", "2", "3", "4", "5"), 3).get(4)).isEqualByComparingTo("100");
    }

    @Test
    void isZeroWhenThePriceOnlyFell() {
        assertThat(Rsi.calculate(values("5", "4", "3", "2", "1"), 3).get(4)).isEqualByComparingTo("0");
    }

    @Test
    void isFiftyWhenThePriceDidNotMove() {
        assertThat(Rsi.calculate(values("7", "7", "7", "7", "7"), 3).get(4)).isEqualByComparingTo("50");
    }

    @Test
    void isFiftyWhenRisesAndFallsAreEqual() {
        // Changes +2, -2: average gain equals average loss.
        assertThat(Rsi.calculate(values("10", "12", "10"), 2).get(2)).isEqualByComparingTo("50");
    }

    @Test
    void needsOneDayMoreThanThePeriod() {
        assertThat(Rsi.calculate(values("1", "2", "3"), 3)).containsExactly(null, null, null);
        assertThat(Rsi.calculate(values("1", "2", "3", "4"), 3).get(3)).isNotNull();
    }

    @Test
    void staysBetweenZeroAndHundred() {
        List<BigDecimal> closes = IndicatorFixtures.wanderingCandles(400).stream().map(c -> c.close()).toList();

        assertThat(Rsi.calculate(closes, 14).subList(14, 400))
                .allSatisfy(rsi -> assertThat(rsi).isBetween(BigDecimal.ZERO, new BigDecimal("100")));
    }
}
