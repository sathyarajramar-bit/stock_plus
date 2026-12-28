package com.stockpulse.pattern.core;

/**
 * The candlestick patterns the application detects. The definition of each is
 * the exact rule the detector applies, written for the reader of a detection.
 */
public enum CandlestickPattern {

    BULLISH_ENGULFING("Bullish Engulfing", PatternDirection.BULLISH, 2,
            "After a decline, a falling candle is followed by a rising candle whose body covers the whole body "
                    + "of the falling one."),
    BEARISH_ENGULFING("Bearish Engulfing", PatternDirection.BEARISH, 2,
            "After a rise, a rising candle is followed by a falling candle whose body covers the whole body of "
                    + "the rising one."),
    DOJI("Doji", PatternDirection.NEUTRAL, 1,
            "Open and close are almost the same: the body is at most a tenth of the day's range. Buyers and "
                    + "sellers ended the day level."),
    HAMMER("Hammer", PatternDirection.BULLISH, 1,
            "After a decline, a candle with a small body at the top of its range and a lower shadow at least "
                    + "twice as long as the body: the price fell during the day and recovered."),
    SHOOTING_STAR("Shooting Star", PatternDirection.BEARISH, 1,
            "After a rise, a candle with a small body at the bottom of its range and an upper shadow at least "
                    + "twice as long as the body: the price rose during the day and fell back."),
    MORNING_STAR("Morning Star", PatternDirection.BULLISH, 3,
            "After a decline, a long falling candle, then a small-bodied candle at or below its close, then a "
                    + "rising candle that closes above the middle of the first candle's body."),
    EVENING_STAR("Evening Star", PatternDirection.BEARISH, 3,
            "After a rise, a long rising candle, then a small-bodied candle at or above its close, then a "
                    + "falling candle that closes below the middle of the first candle's body.");

    private final String displayName;
    private final PatternDirection direction;
    private final int candles;
    private final String definition;

    CandlestickPattern(String displayName, PatternDirection direction, int candles, String definition) {
        this.displayName = displayName;
        this.direction = direction;
        this.candles = candles;
        this.definition = definition;
    }

    public String displayName() {
        return displayName;
    }

    public PatternDirection direction() {
        return direction;
    }

    /** Number of consecutive candles the pattern consists of. */
    public int candles() {
        return candles;
    }

    public String definition() {
        return definition;
    }
}
