package com.stockpulse.pattern.core;

import java.time.LocalDate;

/**
 * One occurrence of a pattern.
 *
 * @param startDate   day of the pattern's first candle
 * @param endDate     day of its last candle; the pattern is known only after this day's close
 * @param explanation what was observed, with the figures that satisfied the rule
 */
public record PatternMatch(CandlestickPattern pattern, LocalDate startDate, LocalDate endDate, String explanation) {
}
