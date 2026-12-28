package com.stockpulse.pattern.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record PatternScanItemResponse(
        String symbol,
        String stockName,
        String sector,
        @Schema(description = "True when this stock's prices are generated sample data") boolean sampleData,
        DetectedPatternResponse detection) {
}
