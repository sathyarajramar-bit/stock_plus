package com.stockpulse.backtest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record BacktestDefaultsResponse(
        @Schema(description = "A starting point for the form; not a recommendation") BacktestParameters parameters,
        @Schema(description = "The longest period that can be tested, in years") int maxYears,
        int maxSymbols,
        @Schema(description = "How many results a user can keep") int maxStoredResults,
        @Schema(description = "The earliest and latest day with stored prices; absent when none are stored")
        LocalDate earliestDate,
        LocalDate latestDate,
        @Schema(description = "How the simulation trades, for display") List<String> rules) {
}
