package com.stockpulse.dashboard.dto;

import com.stockpulse.dashboard.core.MarketOverview.Breadth;
import com.stockpulse.dashboard.core.MarketOverview.Mover;
import com.stockpulse.dashboard.core.MarketOverview.SectorMove;
import com.stockpulse.scoring.core.Classification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Schema(description = "The latest trading day at a glance, worked out from the stocks StockPulse tracks. It is not "
        + "an index and not live: prices are end-of-day.")
public record DashboardResponse(
        String exchange,
        @Schema(description = "The latest trading day with prices; absent when none are stored") LocalDate tradeDate,
        boolean sampleData,
        @Schema(description = "Stocks with a candle on that day") int stocksTracked,
        Breadth breadth,
        List<Mover> gainers,
        List<Mover> losers,
        List<Mover> mostActive,
        List<SectorMove> sectors,
        Scores scores,
        Patterns patterns,
        List<WatchlistSummary> watchlists,
        DataStatus dataStatus) {

    /** @param tradeDate the scored day; absent when nothing is scored */
    public record Scores(LocalDate tradeDate, Map<Classification, Long> stocksByClassification, List<TopScore> top) {
    }

    public record TopScore(String symbol, String stockName, BigDecimal score, Classification classification,
                           String classificationLabel) {
    }

    /** Candlestick patterns that completed on the trading day, by their traditional reading. */
    public record Patterns(int bullish, int bearish, int neutral) {
    }

    /** @param symbols the first stocks of the list, in order */
    public record WatchlistSummary(Long strategyId, String strategyName, LocalDate tradeDate, int stocksSelected,
                                   List<String> symbols) {
    }

    /** When the stored data was last brought up to date; a part is absent when it never ran. */
    public record DataStatus(RunStatus lastSync, RunStatus lastAnalysis) {
    }

    public record RunStatus(String status, Instant startedAt, Instant finishedAt) {
    }
}
