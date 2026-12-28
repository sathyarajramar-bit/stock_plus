package com.stockpulse.portfolio.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "A portfolio valued at the latest stored end-of-day prices. The figures follow from the "
        + "trades the user recorded; they are not checked against a broker's statement and are not tax advice.")
public record PortfolioResponse(
        Long id,
        String name,
        String description,
        Summary summary,
        @Schema(description = "Stocks of which shares are held, largest value first") List<HoldingResponse> holdings,
        @Schema(description = "Stocks that were sold completely") List<ClosedPositionResponse> closedPositions,
        long transactionCount,
        @Schema(description = "The latest trading day among the prices used; absent when nothing is valued")
        LocalDate priceDate,
        @Schema(description = "True when any price used is generated sample data") boolean sampleData,
        Instant createdAt,
        Instant updatedAt) {

    public record Summary(
            @Schema(description = "Cost of all shares held, charges of the purchases included")
            BigDecimal investedAmount,
            @Schema(description = "Value of the holdings that have a price") BigDecimal marketValue,
            @Schema(description = "Market value less the cost of the valued holdings") BigDecimal unrealizedPnl,
            @Schema(description = "Of the cost of the valued holdings; absent when that is zero")
            BigDecimal unrealizedPnlPercent,
            @Schema(description = "Change in value since the previous close") BigDecimal dayChange,
            @Schema(description = "Profit or loss of all sales so far, after charges") BigDecimal realizedPnl,
            @Schema(description = "Charges of all trades") BigDecimal chargesPaid,
            @Schema(description = "Holdings without a stored price, left out of the market value")
            int holdingsWithoutPrice) {
    }

    public record HoldingResponse(
            String symbol,
            String name,
            String sector,
            long quantity,
            @Schema(description = "Cost per share, charges of the purchases included") BigDecimal averageCost,
            BigDecimal investedAmount,
            @Schema(description = "Latest stored close; absent, like the figures below, without a price")
            BigDecimal close,
            LocalDate priceDate,
            BigDecimal marketValue,
            BigDecimal unrealizedPnl,
            BigDecimal unrealizedPnlPercent,
            BigDecimal dayChange,
            @Schema(description = "Share of the holding in the market value of the portfolio, in percent")
            BigDecimal allocationPercent,
            @Schema(description = "Profit or loss of the sales of this stock so far") BigDecimal realizedPnl) {
    }

    public record ClosedPositionResponse(String symbol, String name, BigDecimal realizedPnl, BigDecimal chargesPaid) {
    }
}
