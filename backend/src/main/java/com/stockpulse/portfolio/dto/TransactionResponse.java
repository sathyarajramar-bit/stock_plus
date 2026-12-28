package com.stockpulse.portfolio.dto;

import com.stockpulse.portfolio.core.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record TransactionResponse(
        Long id,
        String symbol,
        String stockName,
        TransactionType type,
        LocalDate tradeDate,
        long quantity,
        BigDecimal price,
        @Schema(description = "quantity × price, before charges") BigDecimal amount,
        BigDecimal charges,
        String note,
        Instant createdAt) {
}
