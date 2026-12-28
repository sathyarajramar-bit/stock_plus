package com.stockpulse.portfolio.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

public record PortfolioSummaryResponse(
        Long id,
        String name,
        String description,
        @Schema(description = "Stocks of which shares are held") int openPositions,
        @Schema(description = "Cost of the shares held, charges of the purchases included") BigDecimal investedAmount,
        Instant createdAt,
        Instant updatedAt) {
}
