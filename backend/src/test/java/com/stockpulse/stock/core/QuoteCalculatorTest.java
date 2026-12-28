package com.stockpulse.stock.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class QuoteCalculatorTest {

    @Test
    void changeIsTheDifferenceFromThePreviousClose() {
        assertThat(QuoteCalculator.change(new BigDecimal("1530.50"), new BigDecimal("1500.00")))
                .isEqualByComparingTo("30.50");
        assertThat(QuoteCalculator.change(new BigDecimal("1470.00"), new BigDecimal("1500.00")))
                .isEqualByComparingTo("-30.00");
    }

    @Test
    void changePercentIsRelativeToThePreviousCloseWithTwoDecimals() {
        assertThat(QuoteCalculator.changePercent(new BigDecimal("1530.50"), new BigDecimal("1500.00")))
                .isEqualTo(new BigDecimal("2.03"));
        assertThat(QuoteCalculator.changePercent(new BigDecimal("1470.00"), new BigDecimal("1500.00")))
                .isEqualTo(new BigDecimal("-2.00"));
    }

    @Test
    void changePercentRoundsHalfUp() {
        // Exactly 0.125 % and -0.125 %: the half goes away from zero.
        assertThat(QuoteCalculator.changePercent(new BigDecimal("1001.25"), new BigDecimal("1000.00")))
                .isEqualTo(new BigDecimal("0.13"));
        assertThat(QuoteCalculator.changePercent(new BigDecimal("998.75"), new BigDecimal("1000.00")))
                .isEqualTo(new BigDecimal("-0.13"));
    }

    @Test
    void anUnchangedPriceIsZeroPercent() {
        assertThat(QuoteCalculator.changePercent(new BigDecimal("250.00"), new BigDecimal("250.0000")))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void withoutAPreviousCloseThereIsNoChange() {
        assertThat(QuoteCalculator.change(new BigDecimal("100"), null)).isNull();
        assertThat(QuoteCalculator.changePercent(new BigDecimal("100"), null)).isNull();
        assertThat(QuoteCalculator.changePercent(new BigDecimal("100"), BigDecimal.ZERO)).isNull();
    }
}
