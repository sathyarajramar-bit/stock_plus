package com.stockpulse.analysis.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "The stocks a strategy singled out for further research on a trading day. Not a list of "
        + "recommendations.")
public record ResearchWatchlistResponse(
        StrategyResponse strategy,
        @Schema(description = "The analysed trading day; absent when the strategy has not been analysed yet")
        LocalDate tradeDate,
        @Schema(description = "Stocks with a candle on that day") long stocksAnalysed,
        @Schema(description = "Of those, the stocks that met the strategy's conditions") long stocksMeetingConditions,
        boolean sampleData,
        List<WatchlistEntryResponse> entries) {
}
