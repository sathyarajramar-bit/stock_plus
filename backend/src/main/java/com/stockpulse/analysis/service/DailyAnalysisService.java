package com.stockpulse.analysis.service;

import com.stockpulse.analysis.core.WatchlistSelector;
import com.stockpulse.analysis.core.WatchlistSelector.Candidate;
import com.stockpulse.analysis.core.WatchlistSelector.Selection;
import com.stockpulse.analysis.dto.AnalysisRunResponse;
import com.stockpulse.analysis.entity.AnalysisRun;
import com.stockpulse.analysis.entity.AnalysisRun.Totals;
import com.stockpulse.analysis.entity.AnalysisStatus;
import com.stockpulse.analysis.entity.AnalysisTrigger;
import com.stockpulse.analysis.entity.TradingStrategy;
import com.stockpulse.analysis.event.AnalysisFinishedEvent;
import com.stockpulse.analysis.repository.AnalysisRunRepository;
import com.stockpulse.analysis.repository.StockAnalysisWriter;
import com.stockpulse.analysis.repository.StockAnalysisWriter.Row;
import com.stockpulse.analysis.repository.StockAnalysisWriter.WriteResult;
import com.stockpulse.analysis.repository.TradingStrategyRepository;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.scoring.entity.ScoringProfileEntity;
import com.stockpulse.scoring.entity.StockScore;
import com.stockpulse.scoring.repository.ScoringProfileRepository;
import com.stockpulse.scoring.repository.StockScoreRepository;
import com.stockpulse.screener.service.ScreenRunService;
import com.stockpulse.screener.service.ScreenRunService.StockEvaluation;
import com.stockpulse.screener.service.ScreenRunService.UniverseEvaluation;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * The last steps of the daily process: for every active strategy, check its
 * conditions against every stock on the latest trading day, combine the result
 * with the day's scores, pick the research watchlist and store all of it.
 *
 * <p>The steps before it (prices, indicators, patterns, scores) have stored
 * their results by the time this runs; it only reads them. Running it again
 * for the same day is harmless: {@link StockAnalysisWriter} keeps one row per
 * stock, strategy and day and leaves rows alone whose content is the same.
 */
@Service
public class DailyAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(DailyAnalysisService.class);

    private static final Exchange EXCHANGE = Exchange.NSE;
    private static final int MAX_ERRORS_REPORTED = 5;

    private final AnalysisRunRepository runRepository;
    private final TradingStrategyRepository strategyRepository;
    private final StrategyService strategyService;
    private final ScreenRunService screenRunService;
    private final ScoringProfileRepository profileRepository;
    private final StockScoreRepository scoreRepository;
    private final StockAnalysisWriter writer;
    private final JsonMapper jsonMapper;
    private final StockPulseProperties properties;
    private final Clock clock;
    private final MarketDataSyncService syncService;
    private final ApplicationEventPublisher events;

    public DailyAnalysisService(AnalysisRunRepository runRepository, TradingStrategyRepository strategyRepository,
                                StrategyService strategyService, ScreenRunService screenRunService,
                                ScoringProfileRepository profileRepository, StockScoreRepository scoreRepository,
                                StockAnalysisWriter writer, JsonMapper jsonMapper, StockPulseProperties properties,
                                Clock clock, MarketDataSyncService syncService,
                                ApplicationEventPublisher events) {
        this.syncService = syncService;
        this.events = events;
        this.runRepository = runRepository;
        this.strategyRepository = strategyRepository;
        this.strategyService = strategyService;
        this.screenRunService = screenRunService;
        this.profileRepository = profileRepository;
        this.scoreRepository = scoreRepository;
        this.writer = writer;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * A run started by an administrator.
     *
     * @throws BusinessException CONFLICT while a market data sync or the work that follows it is in
     *                           progress: scores are incomplete then, and the analysis follows by itself
     */
    public AnalysisRunResponse runManually(String triggeredBy, LocalDate asOf) {
        if (syncService.isExecuting()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Market data is being synced. The analysis runs by "
                    + "itself when the sync has finished.");
        }
        return run(AnalysisTrigger.MANUAL, triggeredBy, asOf);
    }

    /**
     * Analyses the latest trading day up to {@code asOf} and records the run.
     *
     * @param asOf today when null
     * @return the finished run; its status says whether it succeeded
     * @throws BusinessException CONFLICT when an analysis is already running
     */
    public AnalysisRunResponse run(AnalysisTrigger trigger, String triggeredBy, LocalDate asOf) {
        AnalysisRun run;
        try {
            run = runRepository.saveAndFlush(new AnalysisRun(trigger, triggeredBy, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // The database allows a single RUNNING row; a second one is rejected by its unique index.
            throw new BusinessException(ErrorCode.CONFLICT, "An analysis is already running.");
        }
        LocalDate day = asOf != null ? asOf : LocalDate.now(clock.withZone(properties.market().zone()));
        try {
            analyse(run, day);
        } catch (RuntimeException e) {
            log.error("Analysis run {} failed", run.getId(), e);
            run.fail(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), clock.instant());
        }
        run = runRepository.save(run);
        publishFinished(run);
        log.info("Analysis run {} for {}: {} ({} of {} strategies, {} stocks, {} on watchlists; {} results added, "
                        + "{} changed, {} unchanged)", run.getId(), run.getTradeDate(), run.getStatus(),
                run.getStrategiesSucceeded(), run.getStrategiesTotal(), run.getStocksAnalysed(),
                run.getStocksSelected(), run.getRowsInserted(), run.getRowsUpdated(), run.getRowsUnchanged());
        return AnalysisRunResponse.from(run);
    }

    /** The run is over and recorded at this point; a failing listener must not turn it into an error. */
    private void publishFinished(AnalysisRun run) {
        try {
            events.publishEvent(new AnalysisFinishedEvent(run.getId(), run.getTradeDate(),
                    run.getStatus() != AnalysisStatus.FAILED));
        } catch (RuntimeException e) {
            log.error("Follow-up work after analysis run {} failed", run.getId(), e);
        }
    }

    private void analyse(AnalysisRun run, LocalDate asOf) {
        List<TradingStrategy> strategies = strategyRepository.findByActiveTrueOrderByIdAsc();
        if (strategies.isEmpty()) {
            run.fail("No strategy is active.", clock.instant());
            return;
        }
        Long profileId = profileRepository.findByName(ScoringProfileEntity.DEFAULT_NAME)
                .orElseThrow(() -> new IllegalStateException("The default scoring profile is missing")).getId();

        LocalDate tradeDate = null;
        int succeeded = 0;
        int stocksAnalysed = 0;
        int selected = 0;
        int inserted = 0;
        int updated = 0;
        int unchanged = 0;
        List<String> errors = new ArrayList<>();
        for (TradingStrategy strategy : strategies) {
            try {
                StrategyOutcome outcome = analyse(strategy, profileId, asOf, run.getId());
                tradeDate = outcome.tradeDate();
                succeeded++;
                stocksAnalysed = Math.max(stocksAnalysed, outcome.stocksAnalysed());
                selected += outcome.selected();
                inserted += outcome.written().inserted();
                updated += outcome.written().updated();
                unchanged += outcome.written().unchanged();
            } catch (RuntimeException e) {
                log.error("Analysis of strategy '{}' failed", strategy.getName(), e);
                if (errors.size() < MAX_ERRORS_REPORTED) {
                    errors.add(strategy.getName() + ": " + e.getMessage());
                }
            }
        }
        run.complete(tradeDate, new Totals(strategies.size(), succeeded, stocksAnalysed, selected, inserted, updated,
                unchanged), errors.isEmpty() ? null : String.join("; ", errors), clock.instant());
    }

    private StrategyOutcome analyse(TradingStrategy strategy, Long profileId, LocalDate asOf, Long runId) {
        UniverseEvaluation universe = screenRunService.evaluateAll(strategyService.screenOf(strategy), EXCHANGE,
                asOf);
        if (universe.tradeDate() == null) {
            throw new IllegalStateException("No prices are stored up to " + asOf + ".");
        }
        List<StockEvaluation> stocks = universe.stocks();
        List<Long> stockIds = stocks.stream().map(each -> each.stock().getId()).toList();
        Map<Long, StockScore> scores = scoreRepository
                .findByStockIdInAndProfileIdAndTimeframeAndTradeDate(stockIds, profileId, Timeframe.DAILY,
                        universe.tradeDate())
                .stream().collect(Collectors.toMap(StockScore::getStockId, Function.identity()));

        List<Candidate> candidates = stocks.stream()
                .map(each -> new Candidate(each.stock().getSymbol(), each.evaluation().matched(),
                        scores.containsKey(each.stock().getId()) ? scores.get(each.stock().getId()).getScore() : null))
                .toList();
        List<Selection> selections = WatchlistSelector.select(candidates, strategy.getMinScore(),
                strategy.getMaxStocks());

        List<Row> rows = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < stocks.size(); i++) {
            StockEvaluation each = stocks.get(i);
            Selection selection = selections.get(i);
            StockScore score = scores.get(each.stock().getId());
            rows.add(new Row(each.stock().getId(), each.close(), score == null ? null : score.getScore(),
                    score == null ? null : score.getClassification(), each.evaluation().matched(),
                    each.evaluation().missingData(), selection.scoreMet(), selection.selected(), selection.rank(),
                    jsonMapper.writeValueAsString(each.evaluation().metDetails())));
            if (selection.selected()) {
                selected++;
            }
        }
        WriteResult written = writer.replace(strategy.getId(), Timeframe.DAILY, universe.tradeDate(), rows, runId,
                "analysis:" + runId, clock.instant());
        return new StrategyOutcome(universe.tradeDate(), stocks.size(), selected, written);
    }

    /**
     * A run that is still marked as running when the application starts was cut off by a restart.
     * It is closed as failed, or it would block every later run.
     */
    public void closeInterruptedRuns() {
        for (AnalysisRun run : runRepository.findByStatus(AnalysisStatus.RUNNING)) {
            run.fail("Interrupted by an application restart.", clock.instant());
            runRepository.save(run);
            log.warn("Analysis run {} was interrupted by a restart and is marked as failed", run.getId());
        }
    }

    public Page<AnalysisRunResponse> listRuns(int page, int size) {
        return runRepository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "startedAt")))
                .map(AnalysisRunResponse::from);
    }

    private record StrategyOutcome(LocalDate tradeDate, int stocksAnalysed, int selected, WriteResult written) {
    }
}
