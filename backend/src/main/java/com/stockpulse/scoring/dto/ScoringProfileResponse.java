package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.Classification;
import com.stockpulse.scoring.core.ScoreComponent;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "How scores are calculated: the weight and rule of each component, and where each "
        + "classification starts")
public record ScoringProfileResponse(
        String name,
        List<ComponentWeight> components,
        List<ClassificationRange> classifications,
        @Schema(description = "A score is given only when components carrying at least this share of the total "
                + "weight could be rated") int minCoveragePercent,
        Instant updatedAt) {

    /** @param rule how the component is rated from 0 to 100, in words */
    public record ComponentWeight(ScoreComponent component, String label, String description, String rule,
                                  int weight) {
    }

    /** @param minScore the lowest score with this classification */
    public record ClassificationRange(Classification classification, String label, int minScore) {
    }
}
