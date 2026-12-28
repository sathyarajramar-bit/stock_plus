package com.stockpulse.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record SystemInfoResponse(
        @Schema(example = "stockpulse") String name,
        @Schema(description = "Build version; 'dev' when started without build metadata", example = "0.1.0") String version,
        @Schema(description = "Version of the latest applied database migration", example = "1") String schemaVersion,
        @Schema(description = "Configured market data provider", example = "mock") String marketDataProvider,
        @Schema(description = "True when prices are generated sample data, not real market data") boolean sampleData,
        @Schema(description = "Exchange time zone used for trading dates", example = "Asia/Kolkata") String marketZone,
        Instant serverTime) {
}
