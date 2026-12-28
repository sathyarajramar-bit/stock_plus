package com.stockpulse.screener.core;

import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternDirection;
import java.util.Locale;

/**
 * A candlestick pattern completed recently: either one named pattern, or any
 * pattern with a given traditional reading.
 *
 * @param pattern    the pattern to look for; null when {@code direction} is given
 * @param direction  the reading to look for; null when {@code pattern} is given
 * @param withinDays how many trading days back to look; 1 is the screened day alone
 */
public record PatternSeen(CandlestickPattern pattern, PatternDirection direction, int withinDays)
        implements ScreenCondition {

    public PatternSeen {
        if ((pattern == null) == (direction == null)) {
            throw new InvalidScreenException("A pattern condition needs either a pattern or a reading.");
        }
    }

    public static PatternSeen of(CandlestickPattern pattern, int withinDays) {
        return new PatternSeen(pattern, null, withinDays);
    }

    public static PatternSeen withReading(PatternDirection direction, int withinDays) {
        return new PatternSeen(null, direction, withinDays);
    }

    boolean accepts(CandlestickPattern candidate) {
        return pattern != null ? pattern == candidate : candidate.direction() == direction;
    }

    /** "Hammer", or "pattern with a bullish reading". */
    String subject() {
        return pattern != null
                ? pattern.displayName()
                : "pattern with a " + direction.name().toLowerCase(Locale.ROOT) + " reading";
    }

    String period() {
        return withinDays == 1 ? "on the day" : "within the last " + withinDays + " trading days";
    }

    @Override
    public String describe() {
        return (pattern != null ? subject() : "A " + subject()) + " completed " + period();
    }
}
