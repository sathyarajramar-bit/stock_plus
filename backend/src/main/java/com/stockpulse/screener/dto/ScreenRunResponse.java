package com.stockpulse.screener.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record ScreenRunResponse(
        String exchange,
        String timeframe,
        @Schema(description = "The trading day that was screened; absent when no prices are stored")
        LocalDate tradeDate,
        @Schema(description = "True when any screened stock has generated sample prices") boolean sampleData,
        @Schema(description = "The screen in words") String summary,
        @Schema(description = "Stocks with a candle on the screened day") int stocksScreened,
        int stocksMatched,
        @Schema(description = "Active stocks left out because they have no candle on the screened day")
        int stocksWithoutCurrentData,
        @Schema(description = "Screened stocks for which at least one condition could not be checked because "
                + "a value it needs is not stored, for example a 200-day average on a shorter history")
        int stocksMissingData,
        @Schema(description = "One page of the matching stocks") List<ScreenMatchResponse> matches) {
}
