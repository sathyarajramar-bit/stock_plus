package com.stockpulse.scoring.dto;

import com.stockpulse.scoring.core.Classification;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ScoreHistoryResponse(String exchange, String symbol, LocalDate from, LocalDate to, boolean sampleData,
                                   List<Point> scores) {

    public record Point(LocalDate date, BigDecimal score, Classification classification) {
    }
}
