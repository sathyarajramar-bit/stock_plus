package com.stockpulse.marketdata.entity;

public enum SyncStatus {
    RUNNING,
    /** Every stock was synced. */
    SUCCESS,
    /** Some stocks were synced and some failed. */
    PARTIAL,
    /** Nothing could be synced. */
    FAILED
}
