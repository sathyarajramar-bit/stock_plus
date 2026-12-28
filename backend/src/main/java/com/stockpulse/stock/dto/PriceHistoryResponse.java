package com.stockpulse.stock.dto;

import com.stockpulse.common.market.Candle;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record PriceHistoryResponse(
        String exchange,
        String symbol,
        @Schema(example = "DAILY") String timeframe,
        LocalDate from,
        LocalDate to,
        @Schema(description = "True when any returned candle is generated sample data") boolean sampleData,
        @Schema(description = "Oldest first; days without trading or without data are simply absent")
        List<Candle> candles) {
}
