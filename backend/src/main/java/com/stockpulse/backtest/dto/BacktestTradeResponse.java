package com.stockpulse.backtest.dto;

import com.stockpulse.backtest.core.ExitReason;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

public record BacktestTradeResponse(
        int sequence,
        String symbol,
        String stockName,
        @Schema(description = "The day whose close gave the signal; the entry is at the next open") LocalDate signalDate,
        LocalDate entryDate,
        @Schema(description = "Fill price, slippage included") BigDecimal entryPrice,
        LocalDate exitDate,
        BigDecimal exitPrice,
        long quantity,
        ExitReason exitReason,
        String exitReasonLabel,
        BigDecimal grossPnl,
        @Schema(description = "Brokerage and taxes of both orders") BigDecimal costs,
        BigDecimal netPnl,
        BigDecimal returnPercent,
        int holdingDays) {
}
