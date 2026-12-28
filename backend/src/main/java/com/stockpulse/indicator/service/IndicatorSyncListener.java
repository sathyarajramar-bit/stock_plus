package com.stockpulse.indicator.service;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.stockpulse.marketdata.event.SyncFollowUpOrder;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Brings the indicators up to date whenever prices may have changed. It runs
 * on the sync thread right after the sync, so stored indicators never lag
 * behind stored prices for longer than the calculation takes.
 */
@Component
public class IndicatorSyncListener {

    private static final Logger log = LoggerFactory.getLogger(IndicatorSyncListener.class);

    private final IndicatorCalculationService calculationService;

    public IndicatorSyncListener(IndicatorCalculationService calculationService) {
        this.calculationService = calculationService;
    }

    @EventListener
    @Order(SyncFollowUpOrder.INDICATORS)
    public void onSyncFinished(MarketDataSyncFinishedEvent event) {
        if (!event.pricesMayHaveChanged()) {
            log.info("Market data sync {} synced no stock; indicators left as they are", event.runId());
            return;
        }
        calculationService.recalculateAll(Exchange.NSE);
    }
}
