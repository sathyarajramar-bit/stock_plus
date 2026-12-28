package com.stockpulse.screener.core;

import java.time.LocalDate;
import java.util.List;

/**
 * Everything the evaluator may know about one stock: the screened day and what
 * came before it. Nothing later than the screened day belongs in a snapshot.
 *
 * @param current     the screened day
 * @param previous    the trading day before it; null when the stock has no earlier day stored
 * @param recentDates the stock's latest trading days, newest first, starting with the screened day
 * @param patterns    patterns that completed on one of the recent days
 */
public record StockSnapshot(DayValues current, DayValues previous, List<LocalDate> recentDates,
                            List<PatternHit> patterns) {

    public StockSnapshot {
        if (current == null) {
            throw new IllegalArgumentException("A snapshot needs the screened day");
        }
        recentDates = List.copyOf(recentDates);
        patterns = List.copyOf(patterns);
        if (recentDates.isEmpty() || !recentDates.get(0).equals(current.date())) {
            throw new IllegalArgumentException("The recent days must start with the screened day");
        }
        if (previous != null && !previous.date().isBefore(current.date())) {
            throw new IllegalArgumentException("The previous day must be before the screened day");
        }
    }
}
