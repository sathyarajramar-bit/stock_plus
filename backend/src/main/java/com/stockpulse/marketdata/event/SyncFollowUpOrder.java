package com.stockpulse.marketdata.event;

/**
 * The order in which the listeners of {@link MarketDataSyncFinishedEvent} run.
 * Each step reads what the steps before it stored, so the order matters:
 * scores are worked out from indicators and patterns, the daily analysis from all three.
 */
public final class SyncFollowUpOrder {

    public static final int INDICATORS = 100;
    public static final int PATTERNS = 200;
    public static final int SCORES = 300;
    public static final int ANALYSIS = 400;

    private SyncFollowUpOrder() {
    }
}
