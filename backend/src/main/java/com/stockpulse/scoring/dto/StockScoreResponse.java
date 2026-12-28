package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.Classification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "The score of a stock on a trading day. A research classification of past data, not a "
        + "recommendation. Day, score and classification are absent when the stock has no score.")
public record StockScoreResponse(
        String exchange,
        String symbol,
        LocalDate tradeDate,
        @Schema(description = "0 to 100") BigDecimal score,
        Classification classification,
        String classificationLabel,
        @Schema(description = "Share of the profile's total weight that could be rated, in percent")
        Integer coveragePercent,
        boolean sampleData,
        List<ScoreComponentResponse> components) {
}
