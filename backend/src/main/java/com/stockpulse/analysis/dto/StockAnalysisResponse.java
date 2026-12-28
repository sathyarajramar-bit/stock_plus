package com.stockpulse.analysis.dto;

import com.stockpulse.scoring.core.Classification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StockAnalysisResponse(
        LocalDate tradeDate,
        Long strategyId,
        String strategyName,
        @Schema(description = "On the strategy's watchlist of the day") boolean selected,
        Integer rank,
        boolean conditionsMet,
        @Schema(description = "A condition could not be checked for lack of data") boolean missingData,
        boolean scoreMet,
        BigDecimal score,
        Classification classification,
        BigDecimal close,
        List<String> reasons) {
}
