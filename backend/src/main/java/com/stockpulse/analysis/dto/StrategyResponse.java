package com.stockpulse.analysis.dto;

import com.stockpulse.screener.dto.ScreenNodeDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record StrategyResponse(
        Long id,
        String name,
        String description,
        @Schema(description = "The conditions in one sentence; absent when the strategy has none") String conditions,
        ScreenNodeDto definition,
        Integer minScore,
        int maxStocks,
        boolean active,
        @Schema(description = "Delivered with the application; can be switched off but not deleted")
        boolean systemDefined,
        Instant updatedAt) {
}
