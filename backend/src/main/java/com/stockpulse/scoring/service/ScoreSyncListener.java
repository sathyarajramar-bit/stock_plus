package com.stockpulse.scoring.service;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import com.stockpulse.marketdata.event.SyncFollowUpOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Brings the stored scores up to date whenever prices may have changed. It
 * runs after the indicators and patterns of the same sync, which it reads.
 */
@Component
public class ScoreSyncListener {

    private static final Logger log = LoggerFactory.getLogger(ScoreSyncListener.class);

    private final ScoreCalculationService calculationService;

    public ScoreSyncListener(ScoreCalculationService calculationService) {
        this.calculationService = calculationService;
    }

    @EventListener
    @Order(SyncFollowUpOrder.SCORES)
    public void onSyncFinished(MarketDataSyncFinishedEvent event) {
        if (!event.pricesMayHaveChanged()) {
            log.info("Market data sync {} synced no stock; scores left as they are", event.runId());
            return;
        }
        calculationService.recalculateAll(Exchange.NSE);
    }
}
