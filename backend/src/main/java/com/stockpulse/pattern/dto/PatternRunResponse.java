package com.stockpulse.pattern.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record PatternRunResponse(
        int stocksTotal,
        int stocksSucceeded,
        int stocksFailed,
        @Schema(description = "Occurrences that were not stored before") int patternsAdded,
        @Schema(description = "Stored occurrences whose details changed") int patternsChanged,
        @Schema(description = "Stored occurrences that the current prices no longer show") int patternsRemoved,
        long durationMillis,
        @Schema(description = "What went wrong, one entry per failed stock") List<String> errors) {
}
