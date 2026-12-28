package com.stockpulse.scoring.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ScoreRunResponse(
        int stocksTotal,
        int stocksSucceeded,
        int stocksFailed,
        @Schema(description = "Days that had no stored score before") int rowsInserted,
        @Schema(description = "Days whose stored score changed") int rowsUpdated,
        @Schema(description = "Stored scores removed because the day is no longer scored") int rowsDeleted,
        long durationMillis,
        @Schema(description = "What went wrong, one entry per failed stock") List<String> errors) {
}
