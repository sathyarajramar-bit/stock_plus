package com.stockpulse.indicator.core;

import static com.stockpulse.indicator.core.IndicatorFixtures.expected;
import static com.stockpulse.indicator.core.IndicatorFixtures.values;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class BollingerBandsTest {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    @Test
    void bandsLieTwoPopulationStandardDeviationsFromTheAverage() {
        // Closes 2, 4, 6: mean 4, variance (4 + 0 + 4) / 3 = 2.6667, deviation 1.63299.
        // Upper 4 + 2 * 1.63299 = 7.2660, lower 4 - 3.26599 = 0.7340.
        BollingerBands.Result result = BollingerBands.calculate(values("2", "4", "6"), 3, TWO);

        assertThat(result.middle()).isEqualTo(expected(null, null, "4"));
        assertThat(result.upper()).isEqualTo(expected(null, null, "7.2660"));
        assertThat(result.lower()).isEqualTo(expected(null, null, "0.7340"));
    }

    @Test
    void bandsCollapseOntoTheAverageWhenThePriceDoesNotMove() {
        BollingerBands.Result result = BollingerBands.calculate(values("5", "5", "5", "5"), 3, TWO);

        assertThat(result.upper().get(3)).isEqualByComparingTo("5");
        assertThat(result.lower().get(3)).isEqualByComparingTo("5");
    }

    @Test
    void aLargerMultiplierWidensTheBands() {
        List<BigDecimal> closes = values("10", "12", "11", "14", "13");

        BollingerBands.Result two = BollingerBands.calculate(closes, 5, TWO);
        BollingerBands.Result three = BollingerBands.calculate(closes, 5, BigDecimal.valueOf(3));

        // Mean 12, variance (4 + 0 + 1 + 4 + 1) / 5 = 2, deviation 1.41421.
        assertThat(two.upper().get(4)).isEqualByComparingTo("14.8284");
        assertThat(two.lower().get(4)).isEqualByComparingTo("9.1716");
        assertThat(three.upper().get(4)).isEqualByComparingTo("16.2426");
    }

    @Test
    void middleBandIsTheSimpleMovingAverage() {
        List<BigDecimal> closes = IndicatorFixtures.wanderingCandles(80).stream().map(c -> c.close()).toList();

        assertThat(BollingerBands.calculate(closes, 20, TWO).middle()).isEqualTo(Sma.calculate(closes, 20));
    }

    @Test
    void multiplierMustBePositive() {
        assertThatThrownBy(() -> BollingerBands.calculate(values("1", "2"), 2, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
