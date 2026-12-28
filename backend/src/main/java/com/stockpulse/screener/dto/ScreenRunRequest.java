package com.stockpulse.screener.dto;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.screener.core.ScreenField;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record ScreenRunRequest(
        @Schema(description = "The conditions; the outermost part must be a GROUP") @NotNull @Valid
        ScreenNodeDto definition,
        @Schema(description = "NSE when left out") Exchange exchange,
        @Schema(description = "Screen the latest trading day up to this day; today when left out. Nothing "
                + "after the screened day is read.") LocalDate asOf,
        @Schema(description = "Only stocks of these sectors; all sectors when empty")
        @Size(max = 50) List<@NotBlank @Size(max = 100) String> sectors,
        @Schema(description = "Order the matches by this field; by symbol when left out") ScreenField sortBy,
        @Schema(description = "Highest value first; applies to sortBy only") Boolean descending) {
}
