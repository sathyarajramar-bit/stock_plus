package com.stockpulse.indicator.core;

import static com.stockpulse.indicator.core.IndicatorFixtures.expected;
import static com.stockpulse.indicator.core.IndicatorFixtures.values;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class MovingAverageTest {

    @Test
    void smaIsTheMeanOfTheLastDays() {
        assertThat(Sma.calculate(values("1", "2", "3", "4", "5"), 3))
                .isEqualTo(expected(null, null, "2", "3", "4"));
    }

    @Test
    void smaRoundsToFourDecimalsHalfUp() {
        // (1 + 1 + 2) / 3 = 1.33333…, (1 + 2 + 2) / 3 = 1.66666…
        assertThat(Sma.calculate(values("1", "1", "2", "2"), 3)).isEqualTo(expected(null, null, "1.3333", "1.6667"));
    }

    @Test
    void smaWithPeriodOneIsTheInput() {
        assertThat(Sma.calculate(values("7.5", "8.25"), 1)).isEqualTo(expected("7.5", "8.25"));
    }

    @Test
    void smaHasNoValuesWhileTheHistoryIsShorterThanThePeriod() {
        assertThat(Sma.calculate(values("1", "2"), 3)).containsExactly(null, null);
        assertThat(Sma.calculate(List.of(), 3)).isEmpty();
    }

    @Test
    void emaStartsWithTheSimpleMeanAndThenWeightsTheNewValue() {
        // Period 3: weight 2 / (3 + 1) = 0.5. Start (10 + 11 + 12) / 3 = 11.
        // Day 4: 11 + 0.5 * (11 - 11) = 11. Day 5: 11 + 0.5 * (13 - 11) = 12.
        assertThat(Ema.calculate(values("10", "11", "12", "11", "13"), 3))
                .isEqualTo(expected(null, null, "11", "11", "12"));
    }

    @Test
    void emaFollowsASteadyRiseWithAConstantLag() {
        assertThat(Ema.calculate(values("2", "4", "6", "8", "10"), 3)).isEqualTo(expected(null, null, "4", "6", "8"));
    }

    @Test
    void emaReactsFasterThanSmaToAJump() {
        List<BigDecimal> prices = values("10", "10", "10", "10", "10", "20");

        BigDecimal ema = Ema.calculate(prices, 5).get(5);
        BigDecimal sma = Sma.calculate(prices, 5).get(5);

        // EMA: 10 + (2 / 6) * (20 - 10) = 13.3333. SMA: (10 * 4 + 20) / 5 = 12.
        assertThat(ema).isEqualByComparingTo("13.3333");
        assertThat(sma).isEqualByComparingTo("12");
    }

    @Test
    void emaDoesNotAccumulateRoundingOverALongHistory() {
        // A constant series must stay exactly constant, however long it is.
        List<BigDecimal> constant = java.util.Collections.nCopies(2_000, new BigDecimal("123.4567"));

        assertThat(Ema.calculate(constant, 7).get(1_999)).isEqualByComparingTo("123.4567");
    }

    @Test
    void invalidInputIsRejected() {
        assertThatThrownBy(() -> Sma.calculate(values("1"), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Ema.calculate(values("1"), -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Sma.calculate(Arrays.asList(BigDecimal.ONE, null), 1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
