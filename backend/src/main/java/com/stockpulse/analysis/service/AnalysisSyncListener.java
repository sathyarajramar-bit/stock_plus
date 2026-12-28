package com.stockpulse.analysis.service;

import com.stockpulse.analysis.entity.AnalysisTrigger;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import com.stockpulse.marketdata.event.SyncFollowUpOrder;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Runs the analysis after every market data sync, once the indicators,
 * patterns and scores of that sync are stored.
 */
@Component
public class AnalysisSyncListener {

    private static final Logger log = LoggerFactory.getLogger(AnalysisSyncListener.class);

    private final DailyAnalysisService analysisService;
    private final MarketDataSyncRunRepository syncRunRepository;

    public AnalysisSyncListener(DailyAnalysisService analysisService, MarketDataSyncRunRepository syncRunRepository) {
        this.analysisService = analysisService;
        this.syncRunRepository = syncRunRepository;
    }

    @EventListener
    @Order(SyncFollowUpOrder.ANALYSIS)
    public void onSyncFinished(MarketDataSyncFinishedEvent event) {
        if (!event.pricesMayHaveChanged()) {
            log.info("Market data sync {} synced no stock; no analysis", event.runId());
            return;
        }
        boolean scheduled = syncRunRepository.findById(event.runId())
                .map(run -> run.getTrigger() == SyncTrigger.SCHEDULED).orElse(false);
        try {
            analysisService.run(scheduled ? AnalysisTrigger.SCHEDULED : AnalysisTrigger.AFTER_SYNC,
                    "sync:" + event.runId(), null);
        } catch (BusinessException e) {
            log.warn("Analysis after market data sync {} skipped: {}", event.runId(), e.getMessage());
        }
    }
}
