package com.stockpulse.marketdata.entity;

public enum SyncTrigger {
    /** Started by an administrator. */
    MANUAL,
    /** Started when the application started. */
    STARTUP,
    /** Started by the daily schedule. */
    SCHEDULED
}
