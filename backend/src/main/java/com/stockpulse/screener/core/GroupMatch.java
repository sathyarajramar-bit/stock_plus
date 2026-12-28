package com.stockpulse.screener.core;

/** How the members of a group are combined. */
public enum GroupMatch {
    /** Every member must be met (AND). */
    ALL,
    /** At least one member must be met (OR). */
    ANY
}
