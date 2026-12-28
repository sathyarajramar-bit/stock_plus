package com.stockpulse.marketdata.dto;

import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

public record SyncRunResponse(
        Long id,
        String provider,
        String dataType,
        @Schema(example = "MANUAL") String trigger,
        String triggeredBy,
        @Schema(description = "Absent when the run continued each stock's stored history") LocalDate fromDate,
        LocalDate toDate,
        @Schema(example = "SUCCESS") String status,
        int stocksTotal,
        int stocksSucceeded,
        int stocksFailed,
        int rowsInserted,
        int rowsUpdated,
        @Schema(description = "Candles the provider sent that failed validation and were not stored")
        int rowsRejected,
        @Schema(description = "Trading days in the synced range that still have no candle") int rowsMissing,
        String errorMessage,
        Instant startedAt,
        Instant finishedAt) {

    public static SyncRunResponse from(MarketDataSyncRun run) {
        return new SyncRunResponse(run.getId(), run.getProvider(), run.getDataType(), run.getTrigger().name(),
                run.getTriggeredBy(), run.getFromDate(), run.getToDate(), run.getStatus().name(),
                run.getStocksTotal(), run.getStocksSucceeded(), run.getStocksFailed(), run.getRowsInserted(),
                run.getRowsUpdated(), run.getRowsRejected(), run.getRowsMissing(), run.getErrorMessage(),
                run.getStartedAt(), run.getFinishedAt());
    }
}
