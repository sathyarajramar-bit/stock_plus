package com.stockpulse.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record StockSummaryResponse(
        Long id,
        String exchange,
        String symbol,
        String name,
        String sector,
        @Schema(description = "Absent while no prices have been loaded for the stock") QuoteResponse quote) {
}
