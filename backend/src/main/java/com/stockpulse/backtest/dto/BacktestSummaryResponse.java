package com.stockpulse.backtest.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BacktestSummaryResponse(
        Long id,
        String strategyName,
        LocalDate from,
        LocalDate to,
        int totalTrades,
        BigDecimal winRatePercent,
        BigDecimal netPnl,
        BigDecimal totalReturnPercent,
        BigDecimal maxDrawdownPercent,
        boolean sampleData,
        Instant createdAt) {
}
