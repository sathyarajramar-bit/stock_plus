package com.stockpulse.pattern.service;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.stockpulse.marketdata.event.SyncFollowUpOrder;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Brings the stored patterns up to date whenever prices may have changed, on
 * the sync thread right after the sync.
 */
@Component
public class PatternSyncListener {

    private static final Logger log = LoggerFactory.getLogger(PatternSyncListener.class);

    private final PatternDetectionService detectionService;

    public PatternSyncListener(PatternDetectionService detectionService) {
        this.detectionService = detectionService;
    }

    @EventListener
    @Order(SyncFollowUpOrder.PATTERNS)
    public void onSyncFinished(MarketDataSyncFinishedEvent event) {
        if (!event.pricesMayHaveChanged()) {
            log.info("Market data sync {} synced no stock; patterns left as they are", event.runId());
            return;
        }
        detectionService.detectAll(Exchange.NSE);
    }
}
