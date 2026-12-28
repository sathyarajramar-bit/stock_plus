package com.stockpulse.marketdata.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProviderInfoResponse(
        @Schema(example = "mock") String id,
        @Schema(description = "True when the provider serves generated sample data") boolean sampleData,
        boolean intraday,
        boolean liveQuotes) {
}
