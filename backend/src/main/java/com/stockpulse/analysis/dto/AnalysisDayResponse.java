package com.stockpulse.analysis.dto;

import java.time.LocalDate;

/** What a strategy's analysis of one day amounted to. */
public record AnalysisDayResponse(LocalDate tradeDate, long stocksAnalysed, long stocksMeetingConditions,
                                  long stocksSelected) {
}
