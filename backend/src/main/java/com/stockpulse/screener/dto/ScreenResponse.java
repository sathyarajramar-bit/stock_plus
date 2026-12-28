package com.stockpulse.screener.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record ScreenResponse(
        Long id,
        String name,
        String description,
        @Schema(description = "The conditions in words") String summary,
        ScreenNodeDto definition,
        Instant createdAt,
        Instant updatedAt) {
}
