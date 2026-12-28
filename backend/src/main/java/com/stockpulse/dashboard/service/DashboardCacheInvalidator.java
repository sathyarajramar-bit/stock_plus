package com.stockpulse.dashboard.service;

import com.stockpulse.analysis.event.AnalysisFinishedEvent;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Drops the cached dashboards when what they show has changed: after a market data sync with
 * everything that follows it (indicators, patterns, scores), and after an analysis run.
 *
 * <p>It runs after the listeners that recalculate and before the one that tells the open pages
 * to load again, so that a page asking again gets the new figures.
 */
@Component
public class DashboardCacheInvalidator {

    /** Just before the live publisher, which is last. */
    static final int ORDER = Ordered.LOWEST_PRECEDENCE - 10;

    private final CacheManager cacheManager;

    public DashboardCacheInvalidator(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @EventListener
    @Order(ORDER)
    public void onSyncFinished(MarketDataSyncFinishedEvent event) {
        clear();
    }

    @EventListener
    @Order(ORDER)
    public void onAnalysisFinished(AnalysisFinishedEvent event) {
        clear();
    }

    private void clear() {
        Cache cache = cacheManager.getCache(DashboardService.CACHE);
        if (cache != null) {
            cache.clear();
        }
    }
}
