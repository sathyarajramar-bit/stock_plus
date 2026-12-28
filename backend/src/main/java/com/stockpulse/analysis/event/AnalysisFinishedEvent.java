package com.stockpulse.analysis.event;

import java.time.LocalDate;

/**
 * Published when an analysis run has ended and its outcome is stored.
 *
 * @param tradeDate     the analysed trading day; null when the run failed before it was known
 * @param resultsStored false when the run failed and stored nothing
 */
public record AnalysisFinishedEvent(Long runId, LocalDate tradeDate, boolean resultsStored) {
}
