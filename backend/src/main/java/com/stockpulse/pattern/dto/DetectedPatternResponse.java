package com.stockpulse.pattern.dto;

import com.stockpulse.pattern.entity.DetectedPattern;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record DetectedPatternResponse(
        @Schema(example = "BULLISH_ENGULFING") String pattern,
        @Schema(example = "Bullish Engulfing") String name,
        @Schema(description = "How the pattern is traditionally read: BULLISH, BEARISH or NEUTRAL. Not a forecast.")
        String direction,
        @Schema(description = "Number of candles the pattern consists of") int candles,
        @Schema(description = "Day of the pattern's first candle") LocalDate startDate,
        @Schema(description = "Day of its last candle, when it became known") LocalDate detectedDate,
        @Schema(description = "What was observed, with the figures that satisfied the rule") String explanation) {

    public static DetectedPatternResponse from(DetectedPattern row) {
        return new DetectedPatternResponse(row.getPattern().name(), row.getPattern().displayName(),
                row.getDirection().name(), row.getPattern().candles(), row.getStartDate(), row.getDetectedDate(),
                row.getExplanation());
    }
}
