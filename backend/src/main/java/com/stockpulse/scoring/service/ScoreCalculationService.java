package com.stockpulse.scoring.service;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.entity.TechnicalIndicator;
import com.stockpulse.indicator.repository.TechnicalIndicatorRepository;
import com.stockpulse.pattern.repository.DetectedPatternRepository;
import com.stockpulse.scoring.core.ScoreCalculator;
import com.stockpulse.scoring.core.ScoreResult;
import com.stockpulse.scoring.core.ScoringProfile;
import com.stockpulse.scoring.dto.ScoreRunResponse;
import com.stockpulse.scoring.entity.ScoringProfileEntity;
import com.stockpulse.scoring.repository.ScoringProfileRepository;
import com.stockpulse.scoring.repository.StockScoreWriter;
import com.stockpulse.scoring.repository.StockScoreWriter.Row;
import com.stockpulse.scoring.repository.StockScoreWriter.WriteResult;
import com.stockpulse.screener.core.DayValues;
import com.stockpulse.screener.core.PatternHit;
import com.stockpulse.screener.core.PriceFields;
import com.stockpulse.screener.core.ScreenField;
import com.stockpulse.screener.core.StockSnapshot;
import com.stockpulse.screener.service.IndicatorFields;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.repository.StockRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Calculates the score of every stored day of a stock from its stored prices,
 * indicators and patterns, and stores the result.
 *
 * <p>Like indicators and patterns, a stock is always scored over its whole
 * history: stored scores are then exactly what the calculator gives for the
 * stored data and the current profile, and the operation is safe to repeat.
 */
@Service
public class ScoreCalculationService {

    private static final Logger log = LoggerFactory.getLogger(ScoreCalculationService.class);

    private static final String AUDITOR = "scores";
    private static final int MAX_ERRORS_REPORTED = 20;

    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final TechnicalIndicatorRepository indicatorRepository;
    private final DetectedPatternRepository patternRepository;
    private final ScoringProfileRepository profileRepository;
    private final StockScoreWriter writer;
    private final ScoreComponentCodec codec;
    private final Clock clock;

    public ScoreCalculationService(StockRepository stockRepository, StockPriceRepository priceRepository,
                                   TechnicalIndicatorRepository indicatorRepository,
                                   DetectedPatternRepository patternRepository,
                                   ScoringProfileRepository profileRepository, StockScoreWriter writer,
                                   ScoreComponentCodec codec, Clock clock) {
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.indicatorRepository = indicatorRepository;
        this.patternRepository = patternRepository;
        this.profileRepository = profileRepository;
        this.writer = writer;
        this.codec = codec;
        this.clock = clock;
    }

    /** Scores every stock of an exchange with the current profile. One stock failing does not stop the others. */
    public ScoreRunResponse recalculateAll(Exchange exchange) {
        Instant started = clock.instant();
        ScoringProfileEntity profile = profileRepository.findByName(ScoringProfileEntity.DEFAULT_NAME)
                .orElseThrow(() -> new IllegalStateException("The default scoring profile is missing"));
        ScoringProfile rules = profile.toProfile();
        List<Stock> stocks = stockRepository.findByExchange(exchange);
        int succeeded = 0;
        int inserted = 0;
        int updated = 0;
        int deleted = 0;
        List<String> errors = new ArrayList<>();

        for (Stock stock : stocks) {
            try {
                WriteResult result = recalculate(stock, profile.getId(), rules);
                succeeded++;
                inserted += result.inserted();
                updated += result.updated();
                deleted += result.deleted();
            } catch (RuntimeException e) {
                log.error("Scoring failed for {}", stock.getSymbol(), e);
                if (errors.size() < MAX_ERRORS_REPORTED) {
                    errors.add(stock.getSymbol() + ": " + e.getMessage());
                }
            }
        }
        long millis = Duration.between(started, clock.instant()).toMillis();
        log.info("Scores for {}: {} of {} stocks, {} days added, {} changed, {} removed, in {} ms",
                exchange, succeeded, stocks.size(), inserted, updated, deleted, millis);
        return new ScoreRunResponse(stocks.size(), succeeded, stocks.size() - succeeded, inserted, updated, deleted,
                millis, List.copyOf(errors));
    }

    /** Scores every stored day of one stock. A day on which too little can be rated gets no score. */
    public WriteResult recalculate(Stock stock, long profileId, ScoringProfile rules) {
        List<Candle> candles = priceRepository
                .findByStockIdAndTimeframeOrderByTradeDate(stock.getId(), Timeframe.DAILY).stream()
                .map(StockPrice::toCandle).toList();
        Map<LocalDate, TechnicalIndicator> indicators = indicatorRepository
                .findByStockIdAndTimeframe(stock.getId(), Timeframe.DAILY).stream()
                .collect(Collectors.toMap(TechnicalIndicator::getTradeDate, Function.identity()));
        List<PatternHit> patterns = patternRepository.findByStockIdAndTimeframe(stock.getId(), Timeframe.DAILY)
                .stream().map(row -> new PatternHit(row.getPattern(), row.getDetectedDate())).toList();

        List<Row> rows = new ArrayList<>();
        DayValues previous = null;
        for (int i = 0; i < candles.size(); i++) {
            DayValues current = dayValues(candles, i, indicators);
            // Only what the calculator looks at: the scored day and the trading days just before it.
            List<LocalDate> recentDates = new ArrayList<>();
            for (int j = i; j >= 0 && recentDates.size() < ScoreCalculator.PATTERN_DAYS; j--) {
                recentDates.add(candles.get(j).date());
            }
            LocalDate earliest = recentDates.get(recentDates.size() - 1);
            List<PatternHit> recent = patterns.stream()
                    .filter(hit -> !hit.date().isBefore(earliest) && !hit.date().isAfter(current.date()))
                    .sorted(java.util.Comparator.comparing(PatternHit::date).reversed()
                            .thenComparing(PatternHit::pattern))
                    .toList();
            ScoreResult result = ScoreCalculator.score(rules,
                    new StockSnapshot(current, previous, recentDates, recent));
            if (result.scored()) {
                rows.add(new Row(current.date(), result.score(), result.classification(), result.coveragePercent(),
                        codec.toJson(result.components())));
            }
            previous = current;
        }
        return writer.replace(stock.getId(), profileId, Timeframe.DAILY, rows, AUDITOR, clock.instant());
    }

    private static DayValues dayValues(List<Candle> candles, int index, Map<LocalDate, TechnicalIndicator> indicators) {
        LocalDate date = candles.get(index).date();
        Map<ScreenField, BigDecimal> values = new EnumMap<>(PriceFields.at(candles, index));
        TechnicalIndicator row = indicators.get(date);
        if (row != null) {
            values.putAll(IndicatorFields.of(row));
        }
        return new DayValues(date, values);
    }
}
