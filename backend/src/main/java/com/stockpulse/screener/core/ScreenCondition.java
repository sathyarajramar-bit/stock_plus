package com.stockpulse.screener.core;

/** A single condition a stock meets or does not meet on a trading day. */
public sealed interface ScreenCondition extends ScreenNode permits Comparison, PatternSeen {

    /** The condition in words, for example "RSI (14) is below 30". */
    String describe();
}
