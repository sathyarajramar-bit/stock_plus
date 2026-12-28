package com.stockpulse.backtest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

@Schema(description = "The money and exit rules of a backtest")
public record BacktestParameters(
        @Schema(description = "Cash at the start, in rupees", example = "1000000")
        @NotNull(message = "Give the initial capital.")
        @DecimalMin(value = "10000", message = "The initial capital must be at least 10,000.")
        @DecimalMax(value = "1000000000", message = "The initial capital can be at most 1,000,000,000.")
        BigDecimal initialCapital,
        @Schema(description = "Stocks held at once; each gets an equal share of the initial capital", example = "5")
        @NotNull(message = "Give the number of positions.")
        @Min(value = 1, message = "At least one position must be allowed.")
        @Max(value = 50, message = "At most 50 positions can be held at once.") Integer maxPositions,
        @Schema(description = "Sell when the price falls this far below the entry price; absent for no stop",
                example = "5")
        @DecimalMin(value = "0.1", message = "The stop loss must be at least 0.1%.")
        @DecimalMax(value = "90", message = "The stop loss can be at most 90%.") BigDecimal stopLossPercent,
        @Schema(description = "Sell when the price rises this far above the entry price; absent for no target",
                example = "10")
        @DecimalMin(value = "0.1", message = "The target must be at least 0.1%.")
        @DecimalMax(value = "1000", message = "The target can be at most 1000%.") BigDecimal targetPercent,
        @Schema(description = "Sell at the close of this trading day, counting the entry day as the first",
                example = "20")
        @NotNull(message = "Give the longest holding period.")
        @Min(value = 1, message = "A position is held for at least one day.")
        @Max(value = 250, message = "A position can be held for at most 250 trading days.") Integer maxHoldingDays,
        @Schema(description = "Brokerage per order, in percent of its amount", example = "0.03")
        @NotNull(message = "Give the brokerage (0 for none).")
        @DecimalMin(value = "0", message = "Brokerage cannot be negative.")
        @DecimalMax(value = "5", message = "Brokerage can be at most 5%.") BigDecimal brokeragePercent,
        @Schema(description = "Taxes and statutory charges per order, in percent of its amount", example = "0.1")
        @NotNull(message = "Give the taxes (0 for none).")
        @DecimalMin(value = "0", message = "Taxes cannot be negative.")
        @DecimalMax(value = "5", message = "Taxes can be at most 5%.") BigDecimal taxesPercent,
        @Schema(description = "How much worse than the quoted price an order is filled, in percent",
                example = "0.05")
        @NotNull(message = "Give the slippage (0 for none).")
        @DecimalMin(value = "0", message = "Slippage cannot be negative.")
        @DecimalMax(value = "5", message = "Slippage can be at most 5%.") BigDecimal slippagePercent) {

    /** A starting point for the form; not a recommendation. */
    public static BacktestParameters defaults() {
        return new BacktestParameters(new BigDecimal("1000000"), 5, new BigDecimal("5"), new BigDecimal("10"), 20,
                new BigDecimal("0.03"), new BigDecimal("0.1"), new BigDecimal("0.05"));
    }
}
