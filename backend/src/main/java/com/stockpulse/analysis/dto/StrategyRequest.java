package com.stockpulse.analysis.dto;

import com.stockpulse.screener.dto.ScreenNodeDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StrategyRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @Schema(description = "The conditions a stock must meet, in the screener's format; leave out to select "
                + "by score alone") @Valid ScreenNodeDto definition,
        @Schema(description = "The lowest score a stock must have; leave out to select by conditions alone")
        @Min(1) @Max(100) Integer minScore,
        @Schema(description = "How many stocks the watchlist holds at most") @NotNull @Min(1) @Max(100)
        Integer maxStocks,
        @Schema(description = "Whether the daily analysis includes the strategy; true when left out")
        Boolean active) {
}
