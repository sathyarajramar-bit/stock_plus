package com.stockpulse.live.service;

import com.stockpulse.analysis.event.AnalysisFinishedEvent;
import com.stockpulse.live.dto.LiveEvent;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import java.time.Clock;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Turns "data changed" events of the application into messages for connected clients. */
@Component
public class LiveEventPublisher {

    public static final String SOURCE_SYNC = "MARKET_DATA_SYNC";
    public static final String SOURCE_ANALYSIS = "ANALYSIS";

    private final LiveEventsHandler handler;
    private final Clock clock;

    public LiveEventPublisher(LiveEventsHandler handler, Clock clock) {
        this.handler = handler;
        this.clock = clock;
    }

    /** Last of the sync's listeners: indicators, patterns and scores are stored by now. */
    @EventListener
    @Order(Ordered.LOWEST_PRECEDENCE)
    public void onSyncFinished(MarketDataSyncFinishedEvent event) {
        if (event.pricesMayHaveChanged()) {
            handler.broadcast(LiveEvent.dataUpdated(SOURCE_SYNC, null, clock.instant()));
        }
    }

    @EventListener
    public void onAnalysisFinished(AnalysisFinishedEvent event) {
        if (event.resultsStored()) {
            handler.broadcast(LiveEvent.dataUpdated(SOURCE_ANALYSIS, event.tradeDate(), clock.instant()));
        }
    }
}
