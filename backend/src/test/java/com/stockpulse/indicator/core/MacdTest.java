package com.stockpulse.indicator.core;

import static com.stockpulse.indicator.core.IndicatorFixtures.expected;
import static com.stockpulse.indicator.core.IndicatorFixtures.values;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class MacdTest {

    @Test
    void isTheDifferenceOfTwoAveragesWithItsOwnAverageAsSignal() {
        // Closes 1, 3, 2, 5, 4, 7 with fast 2, slow 3, signal 2.
        // EMA(2), weight 2/3: start (1 + 3) / 2 = 2; then 2, 4, 4, 6.
        // EMA(3), weight 1/2: start (1 + 3 + 2) / 3 = 2; then 3.5, 3.75, 5.375.
        // MACD from day 3: 0, 0.5, 0.25, 0.625.
        // Signal, weight 2/3: start (0 + 0.5) / 2 = 0.25; then 0.25, 0.25 + 2/3 * (0.625 - 0.25) = 0.5.
        Macd.Result result = Macd.calculate(values("1", "3", "2", "5", "4", "7"), 2, 3, 2);

        assertThat(result.macd()).isEqualTo(expected(null, null, "0", "0.5", "0.25", "0.625"));
        assertThat(result.signal()).isEqualTo(expected(null, null, null, "0.25", "0.25", "0.5"));
        assertThat(result.histogram()).isEqualTo(expected(null, null, null, "0.25", "0", "0.125"));
    }

    @Test
    void isZeroForAPriceThatDoesNotMove() {
        Macd.Result result = Macd.calculate(Collections.nCopies(60, new BigDecimal("250")), 12, 26, 9);

        assertThat(result.macd().get(59)).isEqualByComparingTo("0");
        assertThat(result.signal().get(59)).isEqualByComparingTo("0");
        assertThat(result.histogram().get(59)).isEqualByComparingTo("0");
    }

    @Test
    void standardSettingsStartOnDay26AndDay34() {
        List<BigDecimal> closes = IndicatorFixtures.wanderingCandles(60).stream().map(c -> c.close()).toList();

        Macd.Result result = Macd.calculate(closes, 12, 26, 9);

        assertThat(result.macd().subList(0, 25)).containsOnlyNulls();
        assertThat(result.macd().subList(25, 60)).doesNotContainNull();
        assertThat(result.signal().subList(0, 33)).containsOnlyNulls();
        assertThat(result.signal().subList(33, 60)).doesNotContainNull();
        assertThat(result.histogram().subList(0, 33)).containsOnlyNulls();
        assertThat(result.histogram().subList(33, 60)).doesNotContainNull();
    }

    @Test
    void isPositiveInASteadyRiseAndNegativeInASteadyFall() {
        List<BigDecimal> rising = java.util.stream.IntStream.range(0, 60).mapToObj(i -> BigDecimal.valueOf(100 + i)).toList();
        List<BigDecimal> falling = java.util.stream.IntStream.range(0, 60).mapToObj(i -> BigDecimal.valueOf(200 - i)).toList();

        assertThat(Macd.calculate(rising, 12, 26, 9).macd().get(59)).isPositive();
        assertThat(Macd.calculate(falling, 12, 26, 9).macd().get(59)).isNegative();
    }

    @Test
    void aShortHistoryGivesNoValues() {
        Macd.Result result = Macd.calculate(values("1", "2", "3"), 12, 26, 9);

        assertThat(result.macd()).containsOnlyNulls().hasSize(3);
        assertThat(result.signal()).containsOnlyNulls().hasSize(3);
    }

    @Test
    void slowPeriodMustBeLongerThanFastPeriod() {
        assertThatThrownBy(() -> Macd.calculate(values("1", "2"), 26, 12, 9))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
