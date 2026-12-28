package com.stockpulse.indicator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record IndicatorSeriesResponse(
        String exchange,
        String symbol,
        @Schema(example = "DAILY") String timeframe,
        LocalDate from,
        LocalDate to,
        @Schema(description = "True when the underlying prices are generated sample data") boolean sampleData,
        IndicatorParametersResponse parameters,
        @Schema(description = "Oldest first, one entry per trading day with stored prices") List<IndicatorPointResponse> points) {
}
