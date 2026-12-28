package com.stockpulse.pattern.core;

import java.math.BigDecimal;

/**
 * The thresholds behind words such as "small", "long" and "after a decline".
 * Candlestick literature describes patterns loosely; these numbers are this
 * application's reading of it, kept in one place so they can be reviewed and
 * changed together.
 */
public final class PatternRules {

    /** The preceding trend is measured over this many candles before the pattern. */
    public static final int TREND_LOOKBACK = 5;

    /** Closes must have moved at least this much over the lookback to count as a decline or a rise. */
    public static final BigDecimal TREND_MIN_CHANGE_PERCENT = new BigDecimal("2");

    /** Doji: the body is at most this share of the day's range. */
    public static final BigDecimal DOJI_MAX_BODY_SHARE = new BigDecimal("0.10");

    /** Hammer and Shooting Star: the body is at most this share of the range. */
    public static final BigDecimal STAR_MAX_BODY_SHARE = new BigDecimal("0.3334");

    /** Hammer and Shooting Star: the long shadow is at least this many times the body. */
    public static final BigDecimal LONG_SHADOW_BODY_MULTIPLE = new BigDecimal("2");

    /** Hammer and Shooting Star: the shadow on the other side is at most this share of the range. */
    public static final BigDecimal SHORT_SHADOW_MAX_SHARE = new BigDecimal("0.10");

    /** Morning and Evening Star: the first candle's body is at least this share of its range. */
    public static final BigDecimal LONG_BODY_MIN_SHARE = new BigDecimal("0.60");

    /** Morning and Evening Star: the middle body is at most this share of the first candle's body. */
    public static final BigDecimal MIDDLE_BODY_MAX_SHARE = new BigDecimal("0.30");

    private PatternRules() {
    }
}
