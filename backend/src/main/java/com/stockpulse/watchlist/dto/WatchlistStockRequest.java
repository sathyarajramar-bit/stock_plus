package com.stockpulse.watchlist.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WatchlistStockRequest(
        @Schema(example = "RELIANCE")
        @NotBlank(message = "Choose a stock.")
        @Size(max = 30, message = "The symbol can have at most 30 characters.") String symbol,
        @Size(max = 500, message = "The note can have at most 500 characters.") String note) {
}
