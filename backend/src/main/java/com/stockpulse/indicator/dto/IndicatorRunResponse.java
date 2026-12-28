package com.stockpulse.indicator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record IndicatorRunResponse(
        int stocksTotal,
        int stocksSucceeded,
        int stocksFailed,
        @Schema(description = "Days that had no stored indicators before") int rowsInserted,
        @Schema(description = "Days whose stored indicators changed") int rowsUpdated,
        @Schema(description = "Stored days removed because their candle no longer exists") int rowsDeleted,
        long durationMillis,
        @Schema(description = "What went wrong, one entry per failed stock") List<String> errors) {
}
