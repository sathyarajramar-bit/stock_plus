package com.stockpulse.analysis.dto;

import com.stockpulse.scoring.core.Classification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

public record WatchlistEntryResponse(
        int rank,
        String symbol,
        String stockName,
        String sector,
        boolean sampleData,
        BigDecimal close,
        BigDecimal score,
        Classification classification,
        String classificationLabel,
        @Schema(description = "What was found for each condition the stock meets") List<String> reasons) {
}
