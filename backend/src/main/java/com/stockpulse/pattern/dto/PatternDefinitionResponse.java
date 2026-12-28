package com.stockpulse.pattern.dto;

import com.stockpulse.pattern.core.CandlestickPattern;
import io.swagger.v3.oas.annotations.media.Schema;

public record PatternDefinitionResponse(
        @Schema(example = "HAMMER") String pattern,
        @Schema(example = "Hammer") String name,
        String direction,
        int candles,
        @Schema(description = "The rule the detector applies, in words") String definition) {

    public static PatternDefinitionResponse from(CandlestickPattern pattern) {
        return new PatternDefinitionResponse(pattern.name(), pattern.displayName(), pattern.direction().name(),
                pattern.candles(), pattern.definition());
    }
}
