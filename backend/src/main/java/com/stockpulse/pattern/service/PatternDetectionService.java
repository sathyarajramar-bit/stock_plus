package com.stockpulse.pattern.service;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.pattern.core.CandlestickPatternDetector;
import com.stockpulse.pattern.core.PatternMatch;
import com.stockpulse.pattern.dto.PatternRunResponse;
import com.stockpulse.pattern.repository.DetectedPatternWriter;
import com.stockpulse.pattern.repository.DetectedPatternWriter.WriteResult;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.repository.StockRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Runs the pattern detector over the stored prices and stores what it finds.
 *
 * <p>Like the indicators, a stock is always processed over its whole stored
 * history, which keeps the stored patterns exactly what the detector gives for
 * the stored candles and makes the operation safe to repeat.
 */
@Service
public class PatternDetectionService {

    private static final Logger log = LoggerFactory.getLogger(PatternDetectionService.class);

    private static final String AUDITOR = "patterns";
    private static final int MAX_ERRORS_REPORTED = 20;

    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final DetectedPatternWriter writer;
    private final Clock clock;

    public PatternDetectionService(StockRepository stockRepository, StockPriceRepository priceRepository,
                                   DetectedPatternWriter writer, Clock clock) {
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.writer = writer;
        this.clock = clock;
    }

    /** Detects patterns for every stock of an exchange. One stock failing does not stop the others. */
    public PatternRunResponse detectAll(Exchange exchange) {
        Instant started = clock.instant();
        List<Stock> stocks = stockRepository.findByExchange(exchange);
        int succeeded = 0;
        int added = 0;
        int changed = 0;
        int removed = 0;
        List<String> errors = new ArrayList<>();

        for (Stock stock : stocks) {
            try {
                WriteResult result = detect(stock);
                succeeded++;
                added += result.inserted();
                changed += result.updated();
                removed += result.deleted();
            } catch (RuntimeException e) {
                log.error("Pattern detection failed for {}", stock.getSymbol(), e);
                if (errors.size() < MAX_ERRORS_REPORTED) {
                    errors.add(stock.getSymbol() + ": " + e.getMessage());
                }
            }
        }
        int failed = stocks.size() - succeeded;
        long millis = Duration.between(started, clock.instant()).toMillis();
        log.info("Patterns for {}: {} of {} stocks, {} added, {} changed, {} removed, in {} ms",
                exchange, succeeded, stocks.size(), added, changed, removed, millis);
        return new PatternRunResponse(stocks.size(), succeeded, failed, added, changed, removed, millis,
                List.copyOf(errors));
    }

    /** Detects the patterns of one stock from its stored daily candles. */
    public WriteResult detect(Stock stock) {
        List<Candle> candles = priceRepository
                .findByStockIdAndTimeframeOrderByTradeDate(stock.getId(), Timeframe.DAILY).stream()
                .map(StockPrice::toCandle)
                .toList();
        List<PatternMatch> matches = CandlestickPatternDetector.detect(candles);
        return writer.replace(stock.getId(), Timeframe.DAILY, matches, AUDITOR, clock.instant());
    }
}
