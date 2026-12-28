package com.stockpulse.portfolio.dto;

import com.stockpulse.portfolio.core.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionRequest(
        @Schema(example = "RELIANCE")
        @NotBlank(message = "Choose a stock.")
        @Size(max = 30, message = "The symbol can have at most 30 characters.") String symbol,
        @NotNull(message = "Say whether this is a purchase or a sale.") TransactionType type,
        @Schema(description = "The day of the trade; not in the future")
        @NotNull(message = "Give the day of the trade.") LocalDate tradeDate,
        @Schema(description = "Whole shares")
        @NotNull(message = "Give the number of shares.")
        @Min(value = 1, message = "The number of shares must be at least 1.")
        @Max(value = 100_000_000, message = "The number of shares is too large.") Long quantity,
        @Schema(description = "Price per share in rupees")
        @NotNull(message = "Give the price per share.")
        @DecimalMin(value = "0.0001", message = "The price must be more than zero.")
        @Digits(integer = 9, fraction = 4, message = "The price can have at most 9 digits and 4 decimals.")
        BigDecimal price,
        @Schema(description = "Brokerage, taxes and fees of this trade as one amount; zero when absent")
        @DecimalMin(value = "0", message = "Charges cannot be negative.")
        @Digits(integer = 12, fraction = 2, message = "Charges can have at most 2 decimals.") BigDecimal charges,
        @Size(max = 500, message = "The note can have at most 500 characters.") String note) {
}
