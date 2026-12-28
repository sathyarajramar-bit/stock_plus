package com.stockpulse.indicator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

public record LatestIndicatorsResponse(
        String exchange,
        String symbol,
        @Schema(example = "DAILY") String timeframe,
        @Schema(description = "True when the underlying prices are generated sample data") boolean sampleData,
        IndicatorParametersResponse parameters,
        @Schema(description = "Close of the day the indicators belong to") BigDecimal close,
        @Schema(description = "Volume of the day the indicators belong to") Long volume,
        @Schema(description = "Absent while no indicators have been calculated for the stock") IndicatorPointResponse indicators) {
}
