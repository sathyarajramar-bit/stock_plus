package com.stockpulse.screener.dto;

/** The kinds of part a screen is built from. */
public enum ScreenNodeType {
    /** Several parts joined by "all of" or "any of". */
    GROUP,
    /** A field compared with a number or another field. */
    COMPARE,
    /** A candlestick pattern that completed recently. */
    PATTERN
}
