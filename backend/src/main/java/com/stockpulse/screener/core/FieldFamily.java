package com.stockpulse.screener.core;

/**
 * What a field measures. Two fields can only be compared with each other when
 * they belong to the same family: a price against a moving average makes sense,
 * a price against an RSI does not.
 */
public enum FieldFamily {
    /** Rupees per share: prices, moving averages, bands, highs and lows. */
    PRICE,
    /** Number of shares traded. */
    VOLUME,
    /** A value between 0 and 100. */
    OSCILLATOR,
    /** MACD line, signal line and histogram. */
    MACD,
    /** A distance in rupees, such as the average true range. */
    RANGE,
    /** A change in percent. */
    PERCENT
}
