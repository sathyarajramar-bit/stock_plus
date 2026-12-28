package com.stockpulse.screener.dto;

import com.stockpulse.screener.core.ScreenField;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record ScreenMatchResponse(
        String symbol,
        String stockName,
        String sector,
        @Schema(description = "True when the stock's prices are generated sample data") boolean sampleData,
        BigDecimal close,
        @Schema(description = "Close against the previous close in percent; absent for a stock's first day")
        BigDecimal changePercent,
        long volume,
        @Schema(description = "The screened day's value of every field the screen uses") Map<ScreenField, BigDecimal> values,
        @Schema(description = "What was found for each condition the stock meets, with the figures")
        List<String> reasons) {
}
