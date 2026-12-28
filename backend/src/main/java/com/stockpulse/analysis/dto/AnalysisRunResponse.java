package com.stockpulse.analysis.dto;

import com.stockpulse.analysis.entity.AnalysisRun;
import com.stockpulse.analysis.entity.AnalysisStatus;
import com.stockpulse.analysis.entity.AnalysisTrigger;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

public record AnalysisRunResponse(
        Long id,
        LocalDate tradeDate,
        AnalysisTrigger trigger,
        String triggeredBy,
        AnalysisStatus status,
        int strategiesTotal,
        int strategiesSucceeded,
        int stocksAnalysed,
        @Schema(description = "Watchlist entries over all strategies") int stocksSelected,
        int rowsInserted,
        int rowsUpdated,
        @Schema(description = "Results that were already stored with the same content and were left untouched")
        int rowsUnchanged,
        String errorMessage,
        Instant startedAt,
        Instant finishedAt) {

    public static AnalysisRunResponse from(AnalysisRun run) {
        return new AnalysisRunResponse(run.getId(), run.getTradeDate(), run.getTrigger(), run.getTriggeredBy(),
                run.getStatus(), run.getStrategiesTotal(), run.getStrategiesSucceeded(), run.getStocksAnalysed(),
                run.getStocksSelected(), run.getRowsInserted(), run.getRowsUpdated(), run.getRowsUnchanged(),
                run.getErrorMessage(), run.getStartedAt(), run.getFinishedAt());
    }
}
