package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.ScoreComponent;
import io.swagger.v3.oas.annotations.media.Schema;

public record ScoreComponentResponse(
        ScoreComponent component,
        String label,
        @Schema(description = "0 to 100; absent when the component could not be rated for lack of data")
        Integer points,
        @Schema(description = "The component's weight in the scoring profile") int weight,
        @Schema(description = "What was found, with the figures") String explanation) {
}
