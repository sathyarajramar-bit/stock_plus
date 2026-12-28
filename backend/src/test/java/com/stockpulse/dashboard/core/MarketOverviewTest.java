package com.stockpulse.dashboard.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.dashboard.core.MarketOverview.Breadth;
import com.stockpulse.dashboard.core.MarketOverview.Mover;
import com.stockpulse.dashboard.core.MarketOverview.SectorMove;
import com.stockpulse.dashboard.core.MarketOverview.StockDay;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarketOverviewTest {

    private static final List<StockDay> DAY = List.of(
            day("AAA", "Banking", "110", "100", 500),     // +10.00%
            day("BBB", "Banking", "95", "100", 900),      // -5.00%
            day("CCC", "Energy", "204", "200", 100),      // +2.00%
            day("DDD", "Energy", "50", "50", 700),        // unchanged
            day("EEE", null, "30", "40", 300),            // -25.00%
            day("NEW", "Energy", "75", null, 800));       // first candle: no change

    @Test
    void breadthCountsRisersFallersAndTheRest() {
        assertThat(MarketOverview.of(DAY, 5).breadth()).isEqualTo(new Breadth(2, 2, 1, 1));
    }

    @Test
    void gainersAndLosersAreOrderedByPercentageMove() {
        MarketOverview overview = MarketOverview.of(DAY, 5);

        assertThat(overview.gainers()).extracting(Mover::symbol).containsExactly("AAA", "CCC");
        assertThat(overview.losers()).extracting(Mover::symbol).containsExactly("EEE", "BBB");
        Mover top = overview.gainers().get(0);
        assertThat(top.change()).isEqualByComparingTo("10");
        assertThat(top.changePercent()).isEqualByComparingTo("10.00");
        assertThat(overview.losers().get(0).changePercent()).isEqualByComparingTo("-25.00");
    }

    @Test
    void theListsAreCutAtTheLimitAndEqualMovesGoBySymbol() {
        List<StockDay> days = List.of(day("ZZZ", "A", "101", "100", 10), day("MMM", "A", "101", "100", 10),
                day("AAA", "A", "101", "100", 10));

        MarketOverview overview = MarketOverview.of(days, 2);

        assertThat(overview.gainers()).extracting(Mover::symbol).containsExactly("AAA", "MMM");
        assertThat(overview.mostActive()).extracting(Mover::symbol).containsExactly("AAA", "MMM");
        assertThat(overview.losers()).isEmpty();
    }

    @Test
    void theMostTradedIncludeAStockWithoutAPreviousClose() {
        assertThat(MarketOverview.of(DAY, 3).mostActive()).extracting(Mover::symbol)
                .containsExactly("BBB", "NEW", "DDD");
        assertThat(MarketOverview.of(DAY, 3).mostActive().get(1).changePercent()).isNull();
    }

    @Test
    void sectorsAverageTheMovesOfTheirStocks() {
        List<SectorMove> sectors = MarketOverview.of(DAY, 5).sectors();

        // Banking: (10 - 5) / 2 = 2.50. Energy: (2 + 0) / 2 = 1.00, the stock without a change left out.
        assertThat(sectors).containsExactly(
                new SectorMove("Banking", 2, 1, 1, new BigDecimal("2.50")),
                new SectorMove("Energy", 2, 1, 0, new BigDecimal("1.00")),
                new SectorMove("Other", 1, 0, 1, new BigDecimal("-25.00")));
    }

    @Test
    void anEmptyDayGivesAnEmptyOverview() {
        MarketOverview overview = MarketOverview.of(List.of(), 5);

        assertThat(overview.breadth()).isEqualTo(new Breadth(0, 0, 0, 0));
        assertThat(overview.gainers()).isEmpty();
        assertThat(overview.sectors()).isEmpty();
    }

    private static StockDay day(String symbol, String sector, String close, String previousClose, long volume) {
        return new StockDay(symbol, symbol + " Ltd", sector, new BigDecimal(close),
                previousClose == null ? null : new BigDecimal(previousClose), volume);
    }
}
