package com.stockpulse.marketdata.service;

import com.stockpulse.common.config.AsyncConfig;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.marketdata.dto.SyncRunResponse;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncTrigger;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/**
 * Starts syncs in the background, so that neither an administrator's request
 * nor the start of the application has to wait for a run to finish. Also does
 * the sync housekeeping at start-up.
 */
@Component
public class MarketDataSyncLauncher implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MarketDataSyncLauncher.class);

    private final MarketDataSyncService syncService;
    private final TaskExecutor executor;
    private final boolean syncOnStartup;

    public MarketDataSyncLauncher(MarketDataSyncService syncService,
                                  @Qualifier(AsyncConfig.MARKET_DATA_SYNC_EXECUTOR) TaskExecutor executor,
                                  StockPulseProperties properties) {
        this.syncService = syncService;
        this.executor = executor;
        this.syncOnStartup = properties.marketData().sync().onStartup();
    }

    /**
     * Registers a run and hands it to the sync thread. Returns as soon as the run
     * is registered; its progress is read from the sync history.
     *
     * @throws BusinessException CONFLICT when a run is already in progress
     */
    public SyncRunResponse launch(SyncTrigger trigger, String triggeredBy, LocalDate from, LocalDate to) {
        MarketDataSyncRun run = syncService.start(trigger, triggeredBy, from, to);
        executor.execute(() -> syncService.execute(run.getId()));
        return SyncRunResponse.from(run);
    }

    /** A run started by an administrator. */
    public SyncRunResponse launchManual(String triggeredBy, LocalDate from, LocalDate to) {
        return launch(SyncTrigger.MANUAL, triggeredBy, from, to);
    }

    @Override
    public void run(ApplicationArguments args) {
        syncService.closeInterruptedRuns();
        if (!syncOnStartup) {
            return;
        }
        try {
            launch(SyncTrigger.STARTUP, "startup", null, null);
        } catch (BusinessException e) {
            log.warn("Start-up market data sync skipped: {}", e.getMessage());
        }
    }
}
