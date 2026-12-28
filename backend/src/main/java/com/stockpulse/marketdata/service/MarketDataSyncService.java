package com.stockpulse.marketdata.service;

import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.dto.SyncRunResponse;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.MarketDataSyncRun.SyncTotals;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.event.MarketDataSyncFinishedEvent;
import com.stockpulse.marketdata.provider.ActiveMarketDataProvider;
import com.stockpulse.marketdata.provider.MarketDataProvider;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.stock.entity.Stock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Runs a market data sync: refresh the stock list, then bring each stock's
 * daily prices up to date, and record what happened.
 *
 * <p>A run is split in two steps. {@link #start} registers it, which fails at
 * once if another run is in progress; {@link #execute} does the work, which can
 * take long and is normally run in the background.
 */
@Service
public class MarketDataSyncService {

    private static final Logger log = LoggerFactory.getLogger(MarketDataSyncService.class);

    /** The exchange covered so far; BSE joins when a provider for it is added. */
    private static final Exchange EXCHANGE = Exchange.NSE;

    private static final int MAX_RANGE_YEARS = 10;
    private static final int MAX_ERRORS_REPORTED = 5;

    private final ActiveMarketDataProvider activeProvider;
    private final InstrumentSyncService instrumentSync;
    private final StockPriceSyncer priceSyncer;
    private final TradingCalendarService calendar;
    private final MarketDataSyncRunRepository runRepository;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final AtomicInteger executing = new AtomicInteger();

    public MarketDataSyncService(ActiveMarketDataProvider activeProvider, InstrumentSyncService instrumentSync,
                                 StockPriceSyncer priceSyncer, TradingCalendarService calendar,
                                 MarketDataSyncRunRepository runRepository, Clock clock,
                                 ApplicationEventPublisher events) {
        this.activeProvider = activeProvider;
        this.instrumentSync = instrumentSync;
        this.priceSyncer = priceSyncer;
        this.calendar = calendar;
        this.runRepository = runRepository;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Registers a new run.
     *
     * @param from first day to fetch for every stock, or null to continue each stock's stored history
     * @param to   last day to fetch, or null for the last completed trading day
     * @throws BusinessException CONFLICT when a run is already in progress, VALIDATION_FAILED for a bad range
     */
    public MarketDataSyncRun start(SyncTrigger trigger, String triggeredBy, LocalDate from, LocalDate to) {
        LocalDate lastCompleted = calendar.lastCompletedTradingDay(EXCHANGE);
        LocalDate effectiveTo = to != null ? to : lastCompleted;
        if (effectiveTo.isAfter(lastCompleted)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "'to' must not be after the last completed trading day (" + lastCompleted + ").");
        }
        if (from != null && from.isAfter(effectiveTo)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "'from' must not be after 'to'.");
        }
        if (from != null && from.isBefore(effectiveTo.minusYears(MAX_RANGE_YEARS))) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "The date range must not exceed " + MAX_RANGE_YEARS + " years.");
        }
        MarketDataSyncRun run = new MarketDataSyncRun(activeProvider.get().id(), trigger, triggeredBy, from,
                effectiveTo, clock.instant());
        try {
            return runRepository.saveAndFlush(run);
        } catch (DataIntegrityViolationException e) {
            // The database allows a single RUNNING row; a second one is rejected by its unique index.
            throw new BusinessException(ErrorCode.CONFLICT, "A market data sync is already running.");
        }
    }

    /**
     * Whether a sync, or the work that follows it (indicators, patterns, scores, analysis), is in
     * progress in this application instance. Derived data is incomplete while it is.
     */
    public boolean isExecuting() {
        return executing.get() > 0;
    }

    /** Does the work of a registered run and stores its outcome. Never throws. */
    public void execute(Long runId) {
        executing.incrementAndGet();
        try {
            syncAndFollowUp(runId);
        } finally {
            executing.decrementAndGet();
        }
    }

    private void syncAndFollowUp(Long runId) {
        MarketDataSyncRun run = runRepository.findById(runId).orElseThrow();
        MarketDataProvider provider = activeProvider.get();
        log.info("Market data sync {} started: provider {}, from {}, to {}", runId, provider.id(),
                run.getFromDate() == null ? "(continue)" : run.getFromDate(), run.getToDate());
        try {
            List<Stock> stocks = instrumentSync.sync(provider, EXCHANGE);
            run.complete(syncPrices(stocks, provider, run), clock.instant());
        } catch (RuntimeException e) {
            log.error("Market data sync {} failed", runId, e);
            run.fail(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), clock.instant());
        }
        runRepository.save(run);
        log.info("Market data sync {} finished: {} ({} of {} stocks, {} inserted, {} updated, {} rejected, {} missing)",
                runId, run.getStatus(), run.getStocksSucceeded(), run.getStocksTotal(), run.getRowsInserted(),
                run.getRowsUpdated(), run.getRowsRejected(), run.getRowsMissing());
        publishFinished(run);
    }

    /** The sync is over and recorded at this point; a failing listener must not turn it into an error. */
    private void publishFinished(MarketDataSyncRun run) {
        try {
            events.publishEvent(new MarketDataSyncFinishedEvent(run.getId(), run.getStocksSucceeded() > 0));
        } catch (RuntimeException e) {
            log.error("Follow-up work after market data sync {} failed", run.getId(), e);
        }
    }

    private SyncTotals syncPrices(List<Stock> stocks, MarketDataProvider provider, MarketDataSyncRun run) {
        int succeeded = 0;
        int inserted = 0;
        int updated = 0;
        int rejected = 0;
        int missing = 0;
        List<String> errors = new ArrayList<>();
        String auditor = "sync:" + run.getId();

        for (Stock stock : stocks) {
            StockPriceSyncer.Result result = priceSyncer.sync(stock, provider, run.getFromDate(), run.getToDate(), auditor);
            if (result.success()) {
                succeeded++;
                inserted += result.inserted();
                updated += result.updated();
                rejected += result.rejected();
                missing += result.missing();
            } else {
                errors.add(result.error());
            }
        }
        return new SyncTotals(stocks.size(), succeeded, errors.size(), inserted, updated, rejected, missing,
                summarize(errors));
    }

    /**
     * A run still marked as running when the application starts was cut off by a
     * shutdown. It is closed as failed, or it would block every later run.
     * This assumes one application instance, which is how the monolith is deployed.
     */
    public void closeInterruptedRuns() {
        for (MarketDataSyncRun run : runRepository.findByStatus(SyncStatus.RUNNING)) {
            run.fail("Interrupted by an application restart.", clock.instant());
            runRepository.save(run);
            log.warn("Market data sync {} was interrupted by a restart and is marked as failed", run.getId());
        }
    }

    public Page<SyncRunResponse> listRuns(int page, int size) {
        return runRepository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "startedAt")))
                .map(SyncRunResponse::from);
    }

    public SyncRunResponse getRun(Long id) {
        return runRepository.findById(id).map(SyncRunResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Sync run", id));
    }

    private static String summarize(List<String> errors) {
        if (errors.isEmpty()) {
            return null;
        }
        String shown = String.join("; ", errors.subList(0, Math.min(errors.size(), MAX_ERRORS_REPORTED)));
        int hidden = errors.size() - MAX_ERRORS_REPORTED;
        return hidden > 0 ? shown + "; and " + hidden + " more" : shown;
    }
}
