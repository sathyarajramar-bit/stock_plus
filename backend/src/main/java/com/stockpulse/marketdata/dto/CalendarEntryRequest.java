package com.stockpulse.marketdata.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CalendarEntryRequest(
        @Schema(description = "false for a holiday, true for a special session on a weekend")
        @NotNull Boolean tradingDay,
        @Schema(example = "Republic Day")
        @NotBlank @Size(max = 200) String description) {
}
