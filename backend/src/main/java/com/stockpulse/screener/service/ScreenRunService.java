package com.stockpulse.screener.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.entity.TechnicalIndicator;
import com.stockpulse.indicator.repository.TechnicalIndicatorRepository;
import com.stockpulse.pattern.entity.DetectedPattern;
import com.stockpulse.pattern.repository.DetectedPatternRepository;
import com.stockpulse.screener.core.Comparison;
import com.stockpulse.screener.core.ConditionGroup;
import com.stockpulse.screener.core.DayValues;
import com.stockpulse.screener.core.Evaluation;
import com.stockpulse.screener.core.PatternHit;
import com.stockpulse.screener.core.PatternSeen;
import com.stockpulse.screener.core.PriceFields;
import com.stockpulse.screener.core.ScreenCondition;
import com.stockpulse.screener.core.ScreenEvaluator;
import com.stockpulse.screener.core.ScreenField;
import com.stockpulse.screener.core.ScreenRules;
import com.stockpulse.screener.core.StockSnapshot;
import com.stockpulse.screener.dto.ScreenMatchResponse;
import com.stockpulse.screener.dto.ScreenRunRequest;
import com.stockpulse.screener.dto.ScreenRunResponse;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs a screen over the active stocks of an exchange.
 *
 * <p>The data of all stocks is read with a handful of queries, whatever the number of
 * stocks, and the conditions are then checked in memory by {@link ScreenEvaluator}.
 * Nothing is stored: the same screen on the same data always gives the same result.
 */
@Service
@Transactional(readOnly = true)
public class ScreenRunService {

    private static final Logger log = LoggerFactory.getLogger(ScreenRunService.class);

    private final ScreenDefinitionCodec codec;
    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final TechnicalIndicatorRepository indicatorRepository;
    private final DetectedPatternRepository patternRepository;
    private final StockPulseProperties properties;
    private final Clock clock;

    public ScreenRunService(ScreenDefinitionCodec codec, StockRepository stockRepository,
                            StockPriceRepository priceRepository, TechnicalIndicatorRepository indicatorRepository,
                            DetectedPatternRepository patternRepository, StockPulseProperties properties,
                            Clock clock) {
        this.codec = codec;
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.indicatorRepository = indicatorRepository;
        this.patternRepository = patternRepository;
        this.properties = properties;
        this.clock = clock;
    }

    /** A page of the stocks that pass the screen of a request. */
    public RunResult run(ScreenRunRequest request, int page, int size) {
        long startedAt = System.nanoTime();
        ConditionGroup screen = codec.toScreen(request.definition());
        Exchange exchange = request.exchange() != null ? request.exchange() : Exchange.NSE;
        LocalDate asOf = request.asOf() != null
                ? request.asOf()
                : LocalDate.now(clock.withZone(properties.market().zone()));

        List<Stock> stocks = universe(exchange, request.sectors());
        Screened screened = screen(screen, stocks, asOf);

        List<Match> matches = new ArrayList<>(screened.matches());
        matches.sort(order(request.sortBy(), Boolean.TRUE.equals(request.descending())));
        PageRequest pageRequest = PageRequest.of(page, size);
        int from = (int) Math.min(pageRequest.getOffset(), matches.size());
        int to = Math.min(from + size, matches.size());
        Set<ScreenField> shown = shownFields(screen, request.sortBy());
        List<ScreenMatchResponse> content = matches.subList(from, to).stream()
                .map(match -> toResponse(match, shown)).toList();

        log.info("Screen over {} {} stocks as of {}: {} matched, {} without current data, {} with missing data, "
                        + "in {} ms", stocks.size(), exchange, screened.tradeDate(), matches.size(),
                screened.withoutCurrentData(), screened.missingData(), (System.nanoTime() - startedAt) / 1_000_000);

        ScreenRunResponse response = new ScreenRunResponse(exchange.name(), Timeframe.DAILY.name(),
                screened.tradeDate(), screened.sampleData(), ScreenRules.describe(screen), screened.evaluated(),
                matches.size(), screened.withoutCurrentData(), screened.missingData(), content);
        return new RunResult(response, new PageImpl<>(content, pageRequest, matches.size()));
    }

    /**
     * Checks a screen against every active stock of an exchange on the latest trading day up to
     * {@code asOf}, and returns what was found for each of them, whether it passes or not.
     *
     * @param screen the screen; null for "no conditions", which every stock passes
     */
    public UniverseEvaluation evaluateAll(ConditionGroup screen, Exchange exchange, LocalDate asOf) {
        Screened screened = screen(screen, universe(exchange, null), asOf);
        List<StockEvaluation> stocks = screened.all().stream()
                .map(match -> new StockEvaluation(match.stock(), match.candle().close(), match.evaluation(),
                        match.sampleData()))
                .toList();
        return new UniverseEvaluation(screened.tradeDate(), stocks, screened.withoutCurrentData());
    }

    /**
     * Checks a screen against one stock on each of its trading days in a period, as it would have
     * been checked at the close of that day: a day's check sees that day and what came before it,
     * and nothing later.
     *
     * @param screen the screen; null for "no conditions", which every day passes
     * @return the stock's candles of the period, oldest first, and the days on which it passed
     */
    public StockHistory history(ConditionGroup screen, Stock stock, LocalDate from, LocalDate to) {
        List<ScreenCondition> conditions = screen == null ? List.of() : ScreenRules.conditions(screen);
        int lookBack = candlesNeeded(conditions);
        // Calendar days that surely hold the trading days a check of the first day looks back on.
        LocalDate since = from.minusDays(lookBack * 2L + 30);
        Long stockId = stock.getId();

        List<Candle> candles = new ArrayList<>();
        boolean sampleData = false;
        for (StockPrice price : priceRepository.findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
                stockId, Timeframe.DAILY, since, to)) {
            candles.add(price.toCandle());
            sampleData |= !price.getTradeDate().isBefore(from)
                    && StockPulseProperties.MOCK_PROVIDER.equalsIgnoreCase(price.getDataSource());
        }
        Map<IndicatorKey, TechnicalIndicator> indicators = new HashMap<>();
        List<PatternHit> patterns = new ArrayList<>();
        if (screen != null) {
            for (TechnicalIndicator row : indicatorRepository
                    .findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(stockId, Timeframe.DAILY, since, to)) {
                indicators.put(new IndicatorKey(stockId, row.getTradeDate()), row);
            }
            if (usesPatterns(conditions)) {
                for (DetectedPattern row : patternRepository
                        .findByStockIdAndTimeframeAndDetectedDateBetweenOrderByDetectedDateAscPatternAsc(
                                stockId, Timeframe.DAILY, since, to)) {
                    patterns.add(new PatternHit(row.getPattern(), row.getDetectedDate()));
                }
            }
        }

        List<Candle> inPeriod = new ArrayList<>();
        Set<LocalDate> matched = new HashSet<>();
        for (int i = 0; i < candles.size(); i++) {
            LocalDate day = candles.get(i).date();
            if (day.isBefore(from)) {
                continue;
            }
            inPeriod.add(candles.get(i));
            if (screen == null) {
                matched.add(day);
                continue;
            }
            // The snapshot is built from the candles up to this day only.
            List<Candle> known = candles.subList(0, i + 1);
            Set<LocalDate> recent = new HashSet<>(recentDates(known));
            List<PatternHit> seen = patterns.stream().filter(hit -> recent.contains(hit.date()))
                    .sorted(Comparator.comparing(PatternHit::date).reversed().thenComparing(PatternHit::pattern))
                    .toList();
            if (ScreenEvaluator.evaluate(screen, snapshot(stockId, known, indicators, seen)).matched()) {
                matched.add(day);
            }
        }
        return new StockHistory(stock, List.copyOf(inPeriod), Set.copyOf(matched), sampleData);
    }

    private List<Stock> universe(Exchange exchange, List<String> sectors) {
        List<Stock> stocks = stockRepository.findByExchangeAndActiveTrueOrderBySymbol(exchange);
        if (sectors == null || sectors.isEmpty()) {
            return stocks;
        }
        Set<String> wanted = sectors.stream().map(String::strip).collect(Collectors.toSet());
        return stocks.stream().filter(stock -> wanted.contains(stock.getSector())).toList();
    }

    /**
     * Checks the screen against every stock on the latest trading day up to {@code asOf}.
     *
     * <p>All stocks are screened on the same day. A stock whose latest candle is older (its last
     * sync failed, or it stopped trading) is left out and counted, because a result that mixes
     * days would compare unlike things without saying so.
     */
    private Screened screen(ConditionGroup screen, List<Stock> stocks, LocalDate asOf) {
        List<Long> stockIds = stocks.stream().map(Stock::getId).toList();
        Optional<LocalDate> latest = stockIds.isEmpty()
                ? Optional.empty()
                : priceRepository.findLastTradeDateUpTo(stockIds, Timeframe.DAILY, asOf);
        if (latest.isEmpty()) {
            return new Screened(null, List.of(), stocks.size(), 0, false);
        }
        LocalDate tradeDate = latest.get();
        List<ScreenCondition> conditions = screen == null ? List.of() : ScreenRules.conditions(screen);

        Map<Long, List<Candle>> candlesByStock = new HashMap<>();
        Set<Long> sampleStocks = new HashSet<>();
        loadCandles(stockIds, tradeDate, candlesNeeded(conditions), candlesByStock, sampleStocks);

        List<Stock> current = stocks.stream()
                .filter(stock -> endsOn(candlesByStock.get(stock.getId()), tradeDate)).toList();
        List<Long> currentIds = current.stream().map(Stock::getId).toList();
        Map<IndicatorKey, TechnicalIndicator> indicators = loadIndicators(currentIds, candlesByStock);
        Map<Long, List<PatternHit>> patterns = usesPatterns(conditions)
                ? loadPatterns(currentIds, candlesByStock, tradeDate)
                : Map.of();

        List<Match> all = new ArrayList<>();
        int missingData = 0;
        for (Stock stock : current) {
            List<Candle> candles = candlesByStock.get(stock.getId());
            StockSnapshot snapshot = snapshot(stock.getId(), candles, indicators,
                    patterns.getOrDefault(stock.getId(), List.of()));
            Evaluation evaluation = screen == null
                    ? new Evaluation(true, List.of())
                    : ScreenEvaluator.evaluate(screen, snapshot);
            if (evaluation.missingData()) {
                missingData++;
            }
            all.add(new Match(stock, candles.get(candles.size() - 1), snapshot.current(), evaluation,
                    sampleStocks.contains(stock.getId())));
        }
        boolean sampleData = current.stream().anyMatch(stock -> sampleStocks.contains(stock.getId()));
        return new Screened(tradeDate, all, stocks.size() - current.size(), missingData, sampleData);
    }

    /**
     * How many candles per stock the conditions need. Two for the day and the one before it;
     * a window of n days before the day needs n more, also for the day before (a cross looks at
     * both days); a pattern condition needs as many days as it looks back.
     */
    private static int candlesNeeded(List<ScreenCondition> conditions) {
        Set<ScreenField> fields = new HashSet<>();
        int patternDays = 0;
        for (ScreenCondition condition : conditions) {
            switch (condition) {
                case Comparison comparison -> {
                    fields.add(comparison.field());
                    if (comparison.operand().isField()) {
                        fields.add(comparison.operand().field());
                    }
                }
                case PatternSeen pattern -> patternDays = Math.max(patternDays, pattern.withinDays());
            }
        }
        return Math.max(PriceFields.longestWindow(fields) + 2, Math.max(patternDays, 2));
    }

    private static boolean usesPatterns(List<ScreenCondition> conditions) {
        return conditions.stream().anyMatch(PatternSeen.class::isInstance);
    }

    private void loadCandles(List<Long> stockIds, LocalDate tradeDate, int perStock,
                             Map<Long, List<Candle>> candlesByStock, Set<Long> sampleStocks) {
        // Calendar days that surely hold the trading days needed: twice as many, plus a month.
        LocalDate since = tradeDate.minusDays(perStock * 2L + 30);
        // The rows arrive newest first per stock; the calculations want oldest first.
        for (StockPrice price : priceRepository.findRecentDaily(stockIds, since, tradeDate, perStock)) {
            candlesByStock.computeIfAbsent(price.getStockId(), id -> new ArrayList<>()).add(0, price.toCandle());
            if (price.getTradeDate().equals(tradeDate)
                    && StockPulseProperties.MOCK_PROVIDER.equalsIgnoreCase(price.getDataSource())) {
                sampleStocks.add(price.getStockId());
            }
        }
    }

    private static boolean endsOn(List<Candle> candles, LocalDate tradeDate) {
        return candles != null && candles.get(candles.size() - 1).date().equals(tradeDate);
    }

    /** The stored indicators of each stock's screened day and the trading day before it. */
    private Map<IndicatorKey, TechnicalIndicator> loadIndicators(List<Long> stockIds,
                                                                 Map<Long, List<Candle>> candlesByStock) {
        Set<LocalDate> days = new HashSet<>();
        for (Long stockId : stockIds) {
            List<Candle> candles = candlesByStock.get(stockId);
            days.add(candles.get(candles.size() - 1).date());
            if (candles.size() > 1) {
                days.add(candles.get(candles.size() - 2).date());
            }
        }
        if (stockIds.isEmpty()) {
            return Map.of();
        }
        return indicatorRepository.findByStockIdInAndTimeframeAndTradeDateIn(stockIds, Timeframe.DAILY, days)
                .stream().collect(Collectors.toMap(
                        row -> new IndicatorKey(row.getStockId(), row.getTradeDate()), row -> row));
    }

    private Map<Long, List<PatternHit>> loadPatterns(List<Long> stockIds, Map<Long, List<Candle>> candlesByStock,
                                                     LocalDate tradeDate) {
        if (stockIds.isEmpty()) {
            return Map.of();
        }
        LocalDate earliest = stockIds.stream()
                .map(id -> recentDates(candlesByStock.get(id)))
                .map(dates -> dates.get(dates.size() - 1))
                .min(Comparator.naturalOrder()).orElse(tradeDate);
        Map<Long, List<PatternHit>> byStock = new HashMap<>();
        for (DetectedPattern row : patternRepository.findByStockIdInAndTimeframeAndDetectedDateBetween(
                stockIds, Timeframe.DAILY, earliest, tradeDate)) {
            byStock.computeIfAbsent(row.getStockId(), id -> new ArrayList<>())
                    .add(new PatternHit(row.getPattern(), row.getDetectedDate()));
        }
        byStock.values().forEach(hits -> hits.sort(
                Comparator.comparing(PatternHit::date).reversed().thenComparing(PatternHit::pattern)));
        return byStock;
    }

    private static StockSnapshot snapshot(Long stockId, List<Candle> candles,
                                          Map<IndicatorKey, TechnicalIndicator> indicators,
                                          List<PatternHit> patterns) {
        int last = candles.size() - 1;
        DayValues current = dayValues(stockId, candles, last, indicators);
        DayValues previous = last > 0 ? dayValues(stockId, candles, last - 1, indicators) : null;
        return new StockSnapshot(current, previous, recentDates(candles), patterns);
    }

    private static DayValues dayValues(Long stockId, List<Candle> candles, int index,
                                       Map<IndicatorKey, TechnicalIndicator> indicators) {
        LocalDate date = candles.get(index).date();
        Map<ScreenField, BigDecimal> values = new EnumMap<>(PriceFields.at(candles, index));
        TechnicalIndicator row = indicators.get(new IndicatorKey(stockId, date));
        if (row != null) {
            values.putAll(IndicatorFields.of(row));
        }
        return new DayValues(date, values);
    }

    /** The latest trading days of a stock, newest first, as far as a pattern condition may look back. */
    private static List<LocalDate> recentDates(List<Candle> candlesOldestFirst) {
        List<LocalDate> dates = new ArrayList<>();
        for (int i = candlesOldestFirst.size() - 1; i >= 0 && dates.size() < ScreenRules.MAX_PATTERN_DAYS; i--) {
            dates.add(candlesOldestFirst.get(i).date());
        }
        return dates;
    }

    /** By symbol; or by a field, stocks without a value for it last, equal values by symbol. */
    private static Comparator<Match> order(ScreenField sortBy, boolean descending) {
        Comparator<Match> bySymbol = Comparator.comparing(match -> match.stock().getSymbol());
        if (sortBy == null) {
            return bySymbol;
        }
        Comparator<BigDecimal> byValue = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        return Comparator.<Match, BigDecimal>comparing(match -> match.day().get(sortBy),
                Comparator.nullsLast(byValue)).thenComparing(bySymbol);
    }

    /** The fields whose values are returned with each match: those the screen uses, in its order. */
    private static Set<ScreenField> shownFields(ConditionGroup screen, ScreenField sortBy) {
        Set<ScreenField> fields = new LinkedHashSet<>();
        for (ScreenCondition condition : ScreenRules.conditions(screen)) {
            if (condition instanceof Comparison comparison) {
                fields.add(comparison.field());
                if (comparison.operand().isField()) {
                    fields.add(comparison.operand().field());
                }
            }
        }
        if (sortBy != null) {
            fields.add(sortBy);
        }
        return fields;
    }

    private static ScreenMatchResponse toResponse(Match match, Set<ScreenField> shown) {
        Map<ScreenField, BigDecimal> values = new LinkedHashMap<>();
        for (ScreenField field : shown) {
            BigDecimal value = match.day().get(field);
            if (value != null) {
                values.put(field, value);
            }
        }
        Stock stock = match.stock();
        return new ScreenMatchResponse(stock.getSymbol(), stock.getName(), stock.getSector(), match.sampleData(),
                match.candle().close(), match.day().get(ScreenField.CHANGE_PERCENT), match.candle().volume(),
                values, match.evaluation().metDetails());
    }

    private record IndicatorKey(Long stockId, LocalDate date) {
    }

    private record Match(Stock stock, Candle candle, DayValues day, Evaluation evaluation, boolean sampleData) {
    }

    /**
     * @param tradeDate          the screened day; null when no prices are stored
     * @param all                every stock with a candle on the screened day, with what was found for it
     * @param withoutCurrentData stocks left out for having none
     * @param missingData        evaluated stocks with a condition that could not be checked
     */
    private record Screened(LocalDate tradeDate, List<Match> all, int withoutCurrentData, int missingData,
                            boolean sampleData) {

        List<Match> matches() {
            return all.stream().filter(match -> match.evaluation().matched()).toList();
        }

        int evaluated() {
            return all.size();
        }
    }

    /** What a screen found for one stock on the screened day. */
    /**
     * @param candles    the stock's candles of the period, oldest first
     * @param matched    the days of the period on which the stock passed the screen
     * @param sampleData whether any candle of the period is generated sample data
     */
    public record StockHistory(Stock stock, List<Candle> candles, Set<LocalDate> matched, boolean sampleData) {
    }

    public record StockEvaluation(Stock stock, BigDecimal close, Evaluation evaluation, boolean sampleData) {
    }

    /**
     * @param tradeDate          the screened day; null when no prices are stored
     * @param stocks             every stock with a candle on that day, by symbol
     * @param withoutCurrentData stocks left out for having none
     */
    public record UniverseEvaluation(LocalDate tradeDate, List<StockEvaluation> stocks, int withoutCurrentData) {
    }

    /**
     * A page of a screen's result.
     *
     * @param paging the page the response was built from, for its paging details only
     */
    public record RunResult(ScreenRunResponse response, Page<?> paging) {
    }
}
