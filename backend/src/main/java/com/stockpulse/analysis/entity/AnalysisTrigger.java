package com.stockpulse.analysis.entity;

public enum AnalysisTrigger {
    /** Part of the daily schedule. */
    SCHEDULED,
    /** Followed a market data sync that was not started by the schedule. */
    AFTER_SYNC,
    /** Started by an administrator. */
    MANUAL
}
