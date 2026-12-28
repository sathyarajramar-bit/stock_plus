package com.stockpulse.marketdata.event;

/**
 * Published when a market data sync run has ended and its outcome is stored.
 * Whatever is derived from prices (indicators, later patterns and scores)
 * listens to it and brings itself up to date.
 *
 * @param pricesMayHaveChanged false when the run failed before any stock was synced
 */
public record MarketDataSyncFinishedEvent(Long runId, boolean pricesMayHaveChanged) {
}
