package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.Classification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "A stock's most recent research score. A research classification, not a recommendation.")
public record ScoreBrief(BigDecimal score, Classification classification, String classificationLabel,
                         LocalDate tradeDate) {
}
