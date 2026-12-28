package com.stockpulse.pattern.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

public record PatternScanResponse(
        String exchange,
        @Schema(example = "DAILY") String timeframe,
        LocalDate from,
        LocalDate to,
        @Schema(description = "One page, newest first; paging details are in the response's meta")
        List<PatternScanItemResponse> detections) {
}
