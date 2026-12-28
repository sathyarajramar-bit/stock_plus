package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.ScoreComponent;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record ScoringProfileRequest(
        @Schema(description = "A weight from 0 to 100 for every component; 0 leaves a component out")
        @NotNull Map<ScoreComponent, @NotNull @Min(0) @Max(100) Integer> weights,
        @NotNull @Min(1) @Max(100) Integer strongMin,
        @NotNull @Min(1) @Max(100) Integer potentialMin,
        @NotNull @Min(1) @Max(100) Integer neutralMin) {
}
