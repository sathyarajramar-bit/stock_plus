package com.stockpulse.screener.core;

/** What became of one condition for one stock. */
public enum ConditionOutcome {
    MET,
    NOT_MET,
    /** A value the condition needs is not stored for this stock, so it could not be checked. */
    NO_DATA
}
