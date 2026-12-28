package com.stockpulse.watchlist.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record WatchlistSummaryResponse(
        Long id,
        String name,
        String description,
        long stockCount,
        @Schema(description = "Whether the list holds the stock asked about; present only when a symbol was given")
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean containsSymbol,
        Instant createdAt,
        Instant updatedAt) {
}
