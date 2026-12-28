package com.stockpulse.analysis.service;

import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.service.MarketDataSyncLauncher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Starts the daily process on its schedule.
 *
 * <p>The schedule starts a market data sync. Everything else follows from the
 * sync's "finished" event, in order: indicators, patterns, scores and then the
 * analysis with its research watchlists. On a day without trading the sync
 * finds nothing new and the analysis finds its results already stored.
 */
@Component
public class DailyAnalysisScheduler implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DailyAnalysisScheduler.class);

    private final MarketDataSyncLauncher syncLauncher;
    private final DailyAnalysisService analysisService;
    private final boolean enabled;

    public DailyAnalysisScheduler(MarketDataSyncLauncher syncLauncher, DailyAnalysisService analysisService,
                                  @Value("${stockpulse.analysis.schedule.enabled}") boolean enabled) {
        this.syncLauncher = syncLauncher;
        this.analysisService = analysisService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${stockpulse.analysis.schedule.cron}", zone = "${stockpulse.market.zone}")
    public void runDaily() {
        if (!enabled) {
            return;
        }
        try {
            syncLauncher.launch(SyncTrigger.SCHEDULED, "schedule", null, null);
            log.info("Daily process started by the schedule");
        } catch (BusinessException e) {
            log.warn("Scheduled daily process skipped: {}", e.getMessage());
        }
    }

    @Override
    public void run(ApplicationArguments args) {
        analysisService.closeInterruptedRuns();
        log.info("Daily process schedule is {}", enabled ? "on" : "off");
    }
}
