package com.stockpulse.pattern.dto;

import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternRules;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

public record PatternCatalogueResponse(
        @Schema(description = "Candles before a pattern over which the preceding trend is measured")
        int trendLookbackDays,
        @Schema(description = "Closes must have moved at least this many percent over the lookback to count as a "
                + "decline or a rise") BigDecimal trendMinChangePercent,
        List<PatternDefinitionResponse> patterns) {

    public static PatternCatalogueResponse standard() {
        return new PatternCatalogueResponse(PatternRules.TREND_LOOKBACK, PatternRules.TREND_MIN_CHANGE_PERCENT,
                Stream.of(CandlestickPattern.values()).map(PatternDefinitionResponse::from).toList());
    }
}
