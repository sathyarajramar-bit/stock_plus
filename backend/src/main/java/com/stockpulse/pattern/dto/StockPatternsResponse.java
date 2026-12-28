package com.stockpulse.pattern.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record StockPatternsResponse(
        String exchange,
        String symbol,
        @Schema(example = "DAILY") String timeframe,
        LocalDate from,
        LocalDate to,
        @Schema(description = "True when the underlying prices are generated sample data") boolean sampleData,
        @Schema(description = "Oldest first, by the day the pattern completed") List<DetectedPatternResponse> patterns) {
}
