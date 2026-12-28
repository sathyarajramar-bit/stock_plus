package com.stockpulse.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

public record StockDetailResponse(
        Long id,
        String exchange,
        String symbol,
        String name,
        String isin,
        String sector,
        String series,
        boolean active,
        @Schema(description = "Absent while no prices have been loaded for the stock") QuoteResponse quote,
        @Schema(description = "Highest high of the 52 weeks ending on the latest trading day") BigDecimal high52Week,
        @Schema(description = "Lowest low of the 52 weeks ending on the latest trading day") BigDecimal low52Week,
        @Schema(description = "First trading day with stored prices") LocalDate historyFrom) {
}
