package com.stockpulse.backtest.dto;

import com.stockpulse.backtest.core.BacktestMetrics;
import com.stockpulse.backtest.core.BacktestSimulator.EquityPoint;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "What trading a strategy's signals would have come to over a past period, under the "
        + "stated rules and costs. A simulation on historical data: it does not predict future results.")
public record BacktestResponse(
        Long id,
        @Schema(description = "Absent once the strategy was deleted") Long strategyId,
        String strategyName,
        @Schema(description = "The strategy's rule as it was when the test ran") String entryRule,
        String exchange,
        LocalDate from,
        LocalDate to,
        @Schema(description = "The stocks named for the test; empty when all tracked stocks were tested")
        List<String> symbols,
        BacktestParameters parameters,
        int stocksTested,
        @Schema(description = "Entry signals that could have been acted on") int signals,
        @Schema(description = "Of those, passed over: no free position, already held, or too little cash")
        int signalsNotTaken,
        BacktestMetrics metrics,
        @Schema(description = "Equity at the close of each trading day") List<EquityPoint> equityCurve,
        @Schema(description = "True when the tested prices are generated sample data") boolean sampleData,
        Instant createdAt) {
}
