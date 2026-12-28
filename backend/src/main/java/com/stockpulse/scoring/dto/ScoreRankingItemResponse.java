package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.Classification;
import java.math.BigDecimal;
import java.util.List;

public record ScoreRankingItemResponse(
        String symbol,
        String stockName,
        String sector,
        boolean sampleData,
        BigDecimal score,
        Classification classification,
        String classificationLabel,
        int coveragePercent,
        List<ScoreComponentResponse> components) {
}
