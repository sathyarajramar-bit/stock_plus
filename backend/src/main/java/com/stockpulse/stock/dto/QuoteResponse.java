package com.stockpulse.stock.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Schema(description = "The latest stored daily candle of a stock and its change from the previous one")
public record QuoteResponse(
        @Schema(description = "Trading day the prices belong to") LocalDate tradeDate,
        BigDecimal open,
        BigDecimal high,
        BigDecimal low,
        BigDecimal close,
        @Schema(description = "Close of the previous stored trading day; absent for the first candle")
        BigDecimal previousClose,
        BigDecimal change,
        @Schema(description = "Change in percent, two decimals") BigDecimal changePercent,
        long volume,
        @Schema(description = "Provider the candle came from", example = "mock") String dataSource,
        @Schema(description = "True when the candle is generated sample data, not real market data")
        boolean sampleData,
        @Schema(description = "When the candle was obtained from the provider") Instant fetchedAt) {
}
