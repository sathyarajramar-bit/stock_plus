package com.stockpulse.portfolio.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.portfolio.core.PortfolioValuation.Holding;
import com.stockpulse.portfolio.core.PortfolioValuation.Result;
import com.stockpulse.portfolio.core.PortfolioValuation.Totals;
import com.stockpulse.portfolio.core.PortfolioValuation.Valued;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortfolioValuationTest {

    @Test
    void aHoldingIsValuedAtTheLatestClose() {
        Result result = PortfolioValuation.value(List.of(holding(1, 10, "1000", "120", "115")));

        Valued valued = result.holdings().get(0);
        assertThat(valued.marketValue()).isEqualByComparingTo("1200.00");
        assertThat(valued.unrealizedPnl()).isEqualByComparingTo("200.00");
        assertThat(valued.unrealizedPnlPercent()).isEqualByComparingTo("20.00");
        assertThat(valued.dayChange()).isEqualByComparingTo("50.00");
        assertThat(valued.allocationPercent()).isEqualByComparingTo("100.00");
    }

    @Test
    void totalsAddUpTheHoldingsAndAllocationSharesTheValue() {
        Result result = PortfolioValuation.value(List.of(
                holding(1, 10, "1000", "120", "115"),     // value 1200, +200, day +50
                holding(2, 20, "2000", "90", "92")));     // value 1800, −200, day −40

        Totals totals = result.totals();
        assertThat(totals.investedAmount()).isEqualByComparingTo("3000.00");
        assertThat(totals.marketValue()).isEqualByComparingTo("3000.00");
        assertThat(totals.unrealizedPnl()).isEqualByComparingTo("0.00");
        assertThat(totals.unrealizedPnlPercent()).isEqualByComparingTo("0.00");
        assertThat(totals.dayChange()).isEqualByComparingTo("10.00");
        assertThat(totals.holdingsWithoutPrice()).isZero();
        assertThat(result.holdings().get(0).allocationPercent()).isEqualByComparingTo("40.00");
        assertThat(result.holdings().get(1).allocationPercent()).isEqualByComparingTo("60.00");
        assertThat(result.holdings().get(1).unrealizedPnlPercent()).isEqualByComparingTo("-10.00");
    }

    @Test
    void aHoldingWithoutAPriceIsListedButLeftOutOfTheValue() {
        Result result = PortfolioValuation.value(List.of(
                holding(1, 10, "1000", "120", "115"),
                holding(2, 5, "500", null, null)));

        assertThat(result.holdings().get(1)).isEqualTo(new Valued(2L, null, null, null, null, null));
        Totals totals = result.totals();
        assertThat(totals.holdingsWithoutPrice()).isEqualTo(1);
        assertThat(totals.investedAmount()).isEqualByComparingTo("1500.00");
        assertThat(totals.valuedInvestedAmount()).isEqualByComparingTo("1000.00");
        assertThat(totals.marketValue()).isEqualByComparingTo("1200.00");
        // Measured against the cost of what could be valued, not against everything.
        assertThat(totals.unrealizedPnl()).isEqualByComparingTo("200.00");
        assertThat(totals.unrealizedPnlPercent()).isEqualByComparingTo("20.00");
        assertThat(result.holdings().get(0).allocationPercent()).isEqualByComparingTo("100.00");
    }

    @Test
    void aFirstCandleHasNoDayChange() {
        Result result = PortfolioValuation.value(List.of(holding(1, 10, "1000", "120", null)));

        assertThat(result.holdings().get(0).dayChange()).isNull();
        assertThat(result.holdings().get(0).marketValue()).isEqualByComparingTo("1200.00");
        assertThat(result.totals().dayChange()).isEqualByComparingTo("0");
    }

    @Test
    void anEmptyPortfolioIsWorthNothingAndHasNoPercentages() {
        Totals totals = PortfolioValuation.value(List.of()).totals();

        assertThat(totals.marketValue()).isEqualByComparingTo("0");
        assertThat(totals.investedAmount()).isEqualByComparingTo("0");
        assertThat(totals.unrealizedPnlPercent()).isNull();
    }

    private static Holding holding(long key, long quantity, String invested, String close, String previousClose) {
        return new Holding(key, quantity, new BigDecimal(invested), close == null ? null : new BigDecimal(close),
                previousClose == null ? null : new BigDecimal(previousClose));
    }
}
