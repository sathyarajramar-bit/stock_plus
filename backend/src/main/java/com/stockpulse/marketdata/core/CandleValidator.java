package com.stockpulse.marketdata.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks candles received from a provider before they are stored. A candle that
 * cannot be right is rejected with its reason; it is never corrected or guessed,
 * because every later calculation trusts the stored prices.
 */
public final class CandleValidator {

    /**
     * @param candles  as received from the provider, in any order
     * @param notAfter the last day a completed candle can exist for
     * @return the usable candles, oldest first, and the rejected ones with reasons
     */
    public Result validate(List<Candle> candles, LocalDate notAfter) {
        List<Candle> valid = new ArrayList<>();
        List<Rejection> rejected = new ArrayList<>();
        Set<LocalDate> seen = new HashSet<>();

        for (Candle candle : candles) {
            String problem = problemWith(candle, notAfter);
            if (problem == null && !seen.add(candle.date())) {
                problem = "more than one candle for the same day";
            }
            if (problem == null) {
                valid.add(candle);
            } else {
                rejected.add(new Rejection(candle, problem));
            }
        }
        valid.sort(Comparator.comparing(Candle::date));
        return new Result(List.copyOf(valid), List.copyOf(rejected));
    }

    /** The first problem found, or null when the candle is consistent. */
    private static String problemWith(Candle candle, LocalDate notAfter) {
        if (candle == null) {
            return "candle is missing";
        }
        if (candle.date() == null) {
            return "date is missing";
        }
        if (candle.open() == null || candle.high() == null || candle.low() == null || candle.close() == null) {
            return "a price is missing";
        }
        if (candle.date().isAfter(notAfter)) {
            return "date is in the future or its trading day is not over";
        }
        if (!isPositive(candle.open()) || !isPositive(candle.high()) || !isPositive(candle.low())
                || !isPositive(candle.close())) {
            return "a price is zero or negative";
        }
        if (candle.high().compareTo(candle.low()) < 0) {
            return "high is below low";
        }
        if (candle.high().compareTo(candle.open()) < 0 || candle.high().compareTo(candle.close()) < 0) {
            return "high is below open or close";
        }
        if (candle.low().compareTo(candle.open()) > 0 || candle.low().compareTo(candle.close()) > 0) {
            return "low is above open or close";
        }
        if (candle.volume() < 0) {
            return "volume is negative";
        }
        return null;
    }

    private static boolean isPositive(BigDecimal price) {
        return price.signum() > 0;
    }

    public record Result(List<Candle> valid, List<Rejection> rejected) {
    }

    public record Rejection(Candle candle, String reason) {
    }
}
