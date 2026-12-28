package com.stockpulse.backtest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record BacktestRequest(
        @Schema(description = "The strategy whose daily selection gives the entry signals")
        @NotNull(message = "Choose a strategy.") Long strategyId,
        @Schema(description = "First day of the tested period")
        @NotNull(message = "Give the first day of the period.") LocalDate from,
        @Schema(description = "Last day of the tested period; not in the future")
        @NotNull(message = "Give the last day of the period.") LocalDate to,
        @Schema(description = "Stocks to test; empty or absent for all tracked stocks")
        @Size(max = 50, message = "At most 50 stocks can be named.")
        List<@NotBlank(message = "A symbol cannot be empty.") String> symbols,
        @NotNull(message = "Give the parameters.") @Valid BacktestParameters parameters) {
}
