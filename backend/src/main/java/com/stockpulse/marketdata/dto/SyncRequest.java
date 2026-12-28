package com.stockpulse.marketdata.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record SyncRequest(
        @Schema(description = "First day to fetch for every stock. Leave out to continue where each stock's "
                + "stored history ends, which is the normal daily use.")
        LocalDate from,
        @Schema(description = "Last day to fetch. Leave out for the last completed trading day.")
        LocalDate to) {
}
