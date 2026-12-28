package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.Classification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record ScoreRankingResponse(
        String exchange,
        String timeframe,
        @Schema(description = "The scored trading day; absent when nothing is scored yet") LocalDate tradeDate,
        @Schema(description = "Stocks per classification on that day, whatever the filter")
        Map<Classification, Long> stocksByClassification,
        @Schema(description = "One page, highest score first") List<ScoreRankingItemResponse> scores) {
}
