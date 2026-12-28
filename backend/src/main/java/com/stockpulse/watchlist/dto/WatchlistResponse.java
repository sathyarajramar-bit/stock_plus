package com.stockpulse.watchlist.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public record WatchlistResponse(
        Long id,
        String name,
        String description,
        @Schema(description = "In the order the stocks were added") List<WatchlistStockResponse> stocks,
        @Schema(description = "True when any quote shown is generated sample data") boolean sampleData,
        Instant createdAt,
        Instant updatedAt) {
}
