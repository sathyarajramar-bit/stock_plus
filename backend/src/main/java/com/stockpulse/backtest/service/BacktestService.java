package com.stockpulse.backtest.service;

import com.stockpulse.analysis.core.WatchlistSelector;
import com.stockpulse.analysis.core.WatchlistSelector.Candidate;
import com.stockpulse.analysis.core.WatchlistSelector.Selection;
import com.stockpulse.analysis.entity.TradingStrategy;
import com.stockpulse.analysis.service.StrategyService;
import com.stockpulse.backtest.core.BacktestMetrics;
import com.stockpulse.backtest.core.BacktestSettings;
import com.stockpulse.backtest.core.BacktestSimulator;
import com.stockpulse.backtest.core.BacktestSimulator.Bar;
import com.stockpulse.backtest.core.BacktestSimulator.EquityPoint;
import com.stockpulse.backtest.core.BacktestSimulator.Signal;
import com.stockpulse.backtest.core.BacktestSimulator.Trade;
import com.stockpulse.backtest.dto.BacktestDefaultsResponse;
import com.stockpulse.backtest.dto.BacktestParameters;
import com.stockpulse.backtest.dto.BacktestRequest;
import com.stockpulse.backtest.dto.BacktestResponse;
import com.stockpulse.backtest.dto.BacktestSummaryResponse;
import com.stockpulse.backtest.dto.BacktestTradeResponse;
import com.stockpulse.backtest.entity.BacktestResult;
import com.stockpulse.backtest.entity.BacktestResult.Subject;
import com.stockpulse.backtest.entity.BacktestTrade;
import com.stockpulse.backtest.repository.BacktestResultRepository;
import com.stockpulse.backtest.repository.BacktestTradeRepository;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.scoring.service.ScoreQueryService;
import com.stockpulse.screener.core.ConditionGroup;
import com.stockpulse.screener.core.ScreenRules;
import com.stockpulse.screener.service.ScreenRunService;
import com.stockpulse.screener.service.ScreenRunService.StockHistory;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.repository.StockRepository;
import com.stockpulse.stock.service.StockService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs backtests and keeps their results. A user sees and deletes only their own.
 *
 * <p>The entry signals of a day are the stocks the strategy would have put on its research
 * watchlist at that day's close, found with the same condition evaluator and the same selection
 * as the daily analysis. The simulation then trades them from the next day's open.
 */
@Service
@Transactional
public class BacktestService {

    static final int MAX_YEARS = 5;
    static final int MAX_SYMBOLS = 50;
    static final int MAX_RESULTS_PER_USER = 50;

    static final List<String> RULES = List.of(
            "A signal is known at the close of its day and is bought at the next trading day's open, never earlier.",
            "Each position gets an equal, fixed share of the initial capital; profits are not reinvested.",
            "When there are more signals than free positions, the highest research score goes first.",
            "A stop or target is filled at its price; a position that opens beyond it is sold at the open.",
            "A day that reaches both the stop and the target counts as the stop.",
            "Every order is filled worse by the slippage and pays brokerage and taxes on its amount.",
            "Positions still open at the end are valued as if sold at their last close.");

    private static final Logger log = LoggerFactory.getLogger(BacktestService.class);
    private static final TypeReference<List<EquityPoint>> EQUITY_CURVE = new TypeReference<>() {
    };
    private static final TypeReference<StoredSettings> SETTINGS = new TypeReference<>() {
    };

    private final BacktestResultRepository resultRepository;
    private final BacktestTradeRepository tradeRepository;
    private final StrategyService strategyService;
    private final ScreenRunService screenRunService;
    private final ScoreQueryService scoreQueryService;
    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final StockService stockService;
    private final StockPulseProperties properties;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public BacktestService(BacktestResultRepository resultRepository, BacktestTradeRepository tradeRepository,
                           StrategyService strategyService, ScreenRunService screenRunService,
                           ScoreQueryService scoreQueryService,
                           StockRepository stockRepository, StockPriceRepository priceRepository,
                           StockService stockService, StockPulseProperties properties, JsonMapper jsonMapper,
                           Clock clock) {
        this.resultRepository = resultRepository;
        this.tradeRepository = tradeRepository;
        this.strategyService = strategyService;
        this.screenRunService = screenRunService;
        this.scoreQueryService = scoreQueryService;
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.stockService = stockService;
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** The settings a result was run with, as they are stored. */
    record StoredSettings(List<String> symbols, BacktestParameters parameters) {
    }

    @Transactional(readOnly = true)
    public BacktestDefaultsResponse defaults(Exchange exchange) {
        List<Long> stockIds = stockRepository.findByExchangeAndActiveTrueOrderBySymbol(exchange).stream()
                .map(Stock::getId).toList();
        LocalDate earliest = null;
        LocalDate latest = null;
        if (!stockIds.isEmpty()) {
            latest = priceRepository.findLastTradeDateUpTo(stockIds, Timeframe.DAILY, today()).orElse(null);
            for (Long stockId : stockIds) {
                LocalDate first = priceRepository.findFirstTradeDate(stockId, Timeframe.DAILY).orElse(null);
                if (first != null && (earliest == null || first.isBefore(earliest))) {
                    earliest = first;
                }
            }
        }
        return new BacktestDefaultsResponse(BacktestParameters.defaults(), MAX_YEARS, MAX_SYMBOLS,
                MAX_RESULTS_PER_USER, earliest, latest, RULES);
    }

    public BacktestResponse run(Long userId, Exchange exchange, BacktestRequest request) {
        long startedAt = System.nanoTime();
        LocalDate from = request.from();
        LocalDate to = request.to();
        if (!from.isBefore(to)) {
            throw invalid("The period must end after it starts.");
        }
        if (to.isAfter(today())) {
            throw invalid("The period cannot end in the future.");
        }
        if (from.plusYears(MAX_YEARS).isBefore(to)) {
            throw invalid("The period can be at most " + MAX_YEARS + " years long.");
        }
        BacktestParameters parameters = request.parameters();
        if (parameters.stopLossPercent() == null && parameters.targetPercent() == null
                && parameters.maxHoldingDays() == null) {
            throw invalid("Give at least one way out of a position.");
        }
        if (resultRepository.countByUserId(userId) >= MAX_RESULTS_PER_USER) {
            throw new BusinessException(ErrorCode.CONFLICT, "You can keep at most " + MAX_RESULTS_PER_USER
                    + " backtest results. Delete one you no longer need.");
        }
        TradingStrategy strategy = strategyService.get(request.strategyId());
        ConditionGroup screen = strategyService.screenOf(strategy);
        Map<String, Stock> stocks = stocksToTest(exchange, request.symbols());

        // What each stock looked like at the close of each day: whether it met the conditions, and its score.
        Map<String, List<Bar>> bars = new HashMap<>();
        Map<LocalDate, List<Candidate>> candidatesByDay = new TreeMap<>();
        boolean sampleData = false;
        for (Stock stock : stocks.values()) {
            StockHistory history = screenRunService.history(screen, stock, from, to);
            if (history.candles().isEmpty()) {
                continue;
            }
            sampleData |= history.sampleData();
            Map<LocalDate, BigDecimal> scores = scoreQueryService.scoresByDay(stock.getId(), from, to);
            List<Bar> series = new ArrayList<>();
            for (Candle candle : history.candles()) {
                series.add(new Bar(candle.date(), candle.open(), candle.high(), candle.low(), candle.close()));
                candidatesByDay.computeIfAbsent(candle.date(), day -> new ArrayList<>()).add(new Candidate(
                        stock.getSymbol(), history.matched().contains(candle.date()), scores.get(candle.date())));
            }
            bars.put(stock.getSymbol(), series);
        }
        if (bars.isEmpty()) {
            throw invalid("No prices are stored for this period.");
        }

        // The signals of a day are the day's research watchlist of the strategy.
        List<Signal> signals = new ArrayList<>();
        candidatesByDay.forEach((day, candidates) -> {
            Map<String, BigDecimal> scoreOf = new HashMap<>();
            candidates.forEach(candidate -> scoreOf.put(candidate.symbol(), candidate.score()));
            for (Selection selection : WatchlistSelector.select(candidates, strategy.getMinScore(),
                    strategy.getMaxStocks())) {
                if (selection.selected()) {
                    signals.add(new Signal(selection.symbol(), day, scoreOf.get(selection.symbol())));
                }
            }
        });

        BacktestSettings settings = new BacktestSettings(parameters.initialCapital(), parameters.maxPositions(),
                parameters.stopLossPercent(), parameters.targetPercent(), parameters.maxHoldingDays(),
                parameters.brokeragePercent(), parameters.taxesPercent(), parameters.slippagePercent());
        BacktestSimulator.Result simulation = BacktestSimulator.run(settings, bars, signals);
        BacktestMetrics metrics = BacktestMetrics.of(simulation.trades(), simulation.equityCurve(),
                parameters.initialCapital());

        List<String> named = request.symbols() == null || request.symbols().isEmpty()
                ? List.of() : List.copyOf(stocks.keySet());
        BacktestResult result = resultRepository.save(new BacktestResult(
                new Subject(userId, strategy.getId(), strategy.getName(), describe(strategy, screen), exchange, from,
                        to, bars.size(), sampleData),
                jsonMapper.writeValueAsString(new StoredSettings(named, parameters)),
                simulation.signals(), simulation.signalsNotTaken(), metrics,
                jsonMapper.writeValueAsString(metrics), jsonMapper.writeValueAsString(simulation.equityCurve())));
        List<BacktestTrade> trades = new ArrayList<>();
        int sequence = 0;
        for (Trade trade : simulation.trades()) {
            trades.add(new BacktestTrade(result.getId(), ++sequence, stocks.get(trade.symbol()).getId(), trade));
        }
        tradeRepository.saveAll(trades);
        log.info("User {} backtested '{}' on {} stocks from {} to {}: {} signals, {} trades, net {} in {} ms",
                userId, strategy.getName(), bars.size(), from, to, simulation.signals(), trades.size(),
                metrics.netPnl(), (System.nanoTime() - startedAt) / 1_000_000);
        return toResponse(result);
    }

    @Transactional(readOnly = true)
    public Page<BacktestSummaryResponse> list(Long userId, int page, int size) {
        return resultRepository.findOfUser(userId, PageRequest.of(page, size))
                .map(result -> new BacktestSummaryResponse(result.getId(), result.getStrategyName(),
                        result.getFromDate(), result.getToDate(), result.getTotalTrades(),
                        result.getWinRatePercent(), result.getNetPnl(), result.getTotalReturnPercent(),
                        result.getMaxDrawdownPercent(), result.isSampleData(), result.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public BacktestResponse get(Long userId, Long resultId) {
        return toResponse(find(userId, resultId));
    }

    @Transactional(readOnly = true)
    public Page<BacktestTradeResponse> listTrades(Long userId, Long resultId, int page, int size) {
        BacktestResult result = find(userId, resultId);
        Page<BacktestTrade> trades = tradeRepository.findByResultIdOrderBySequence(result.getId(),
                PageRequest.of(page, size));
        Map<Long, Stock> stocks = new HashMap<>();
        for (Stock stock : stockRepository.findAllById(trades.stream().map(BacktestTrade::getStockId).toList())) {
            stocks.put(stock.getId(), stock);
        }
        return trades.map(trade -> {
            Stock stock = stocks.get(trade.getStockId());
            return new BacktestTradeResponse(trade.getSequence(), stock.getSymbol(), stock.getName(),
                    trade.getSignalDate(), trade.getEntryDate(), trade.getEntryPrice(), trade.getExitDate(),
                    trade.getExitPrice(), trade.getQuantity(), trade.getExitReason(), trade.getExitReason().label(),
                    trade.getGrossPnl(), trade.getCosts(), trade.getNetPnl(), trade.getReturnPercent(),
                    trade.getHoldingDays());
        });
    }

    /** Deletes the result with its trades (the database removes them with it). */
    public void delete(Long userId, Long resultId) {
        resultRepository.delete(find(userId, resultId));
        log.info("User {} deleted backtest result {}", userId, resultId);
    }

    /** The stocks to test by symbol, in symbol order: the named ones, or all that are tracked. */
    private Map<String, Stock> stocksToTest(Exchange exchange, List<String> symbols) {
        Map<String, Stock> stocks = new TreeMap<>();
        if (symbols == null || symbols.isEmpty()) {
            stockRepository.findByExchangeAndActiveTrueOrderBySymbol(exchange)
                    .forEach(stock -> stocks.put(stock.getSymbol(), stock));
            if (stocks.isEmpty()) {
                throw invalid("No stocks are tracked yet.");
            }
            return stocks;
        }
        for (String symbol : symbols) {
            Stock stock = stockService.getStock(exchange, symbol);
            stocks.put(stock.getSymbol(), stock);
        }
        return stocks;
    }

    private static String describe(TradingStrategy strategy, ConditionGroup screen) {
        List<String> parts = new ArrayList<>();
        if (screen != null) {
            parts.add(ScreenRules.describe(screen));
        }
        if (strategy.getMinScore() != null) {
            parts.add("Research score of at least " + strategy.getMinScore());
        }
        parts.add("At most " + strategy.getMaxStocks() + " stocks a day, highest score first");
        return String.join(". ", parts) + ".";
    }

    /** Another user's result is reported as not found, so that its existence is not revealed. */
    private BacktestResult find(Long userId, Long resultId) {
        return resultRepository.findByIdAndUserId(resultId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Backtest result", resultId));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(properties.market().zone()));
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.VALIDATION_FAILED, message);
    }

    private BacktestResponse toResponse(BacktestResult result) {
        StoredSettings settings = jsonMapper.readValue(result.getSettings(), SETTINGS);
        return new BacktestResponse(result.getId(), result.getStrategyId(), result.getStrategyName(),
                result.getEntryRule(), result.getExchange().name(), result.getFromDate(), result.getToDate(),
                settings.symbols(), settings.parameters(), result.getStocksTested(), result.getSignals(),
                result.getSignalsNotTaken(), jsonMapper.readValue(result.getMetrics(), BacktestMetrics.class),
                jsonMapper.readValue(result.getEquityCurve(), EQUITY_CURVE), result.isSampleData(),
                result.getCreatedAt());
    }
}
