package com.stockpulse.indicator.service;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.core.IndicatorSnapshot;
import com.stockpulse.indicator.core.StandardIndicators;
import com.stockpulse.indicator.dto.IndicatorRunResponse;
import com.stockpulse.indicator.repository.TechnicalIndicatorWriter;
import com.stockpulse.indicator.repository.TechnicalIndicatorWriter.WriteResult;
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
 * Calculates the standard indicators from the stored prices and stores them.
 *
 * <p>A stock is always recalculated over its whole stored history. That keeps
 * the stored values exactly what the calculators give for that history, also
 * after a price was corrected or older history was loaded, and it makes the
 * operation safe to repeat: unchanged days are not rewritten.
 */
@Service
public class IndicatorCalculationService {

    private static final Logger log = LoggerFactory.getLogger(IndicatorCalculationService.class);

    private static final String AUDITOR = "indicators";
    private static final int MAX_ERRORS_REPORTED = 20;

    private final StockRepository stockRepository;
    private final StockPriceRepository priceRepository;
    private final TechnicalIndicatorWriter writer;
    private final Clock clock;

    public IndicatorCalculationService(StockRepository stockRepository, StockPriceRepository priceRepository,
                                       TechnicalIndicatorWriter writer, Clock clock) {
        this.stockRepository = stockRepository;
        this.priceRepository = priceRepository;
        this.writer = writer;
        this.clock = clock;
    }

    /**
     * Recalculates every stock of an exchange, also delisted ones, whose history
     * stays available. One stock failing does not stop the others.
     */
    public IndicatorRunResponse recalculateAll(Exchange exchange) {
        Instant started = clock.instant();
        List<Stock> stocks = stockRepository.findByExchange(exchange);
        int succeeded = 0;
        int inserted = 0;
        int updated = 0;
        int deleted = 0;
        List<String> errors = new ArrayList<>();

        for (Stock stock : stocks) {
            try {
                WriteResult result = recalculate(stock);
                succeeded++;
                inserted += result.inserted();
                updated += result.updated();
                deleted += result.deleted();
            } catch (RuntimeException e) {
                log.error("Indicator calculation failed for {}", stock.getSymbol(), e);
                if (errors.size() < MAX_ERRORS_REPORTED) {
                    errors.add(stock.getSymbol() + ": " + e.getMessage());
                }
            }
        }
        int failed = stocks.size() - succeeded;
        long millis = Duration.between(started, clock.instant()).toMillis();
        log.info("Indicators for {}: {} of {} stocks, {} days added, {} changed, {} removed, in {} ms",
                exchange, succeeded, stocks.size(), inserted, updated, deleted, millis);
        return new IndicatorRunResponse(stocks.size(), succeeded, failed, inserted, updated, deleted, millis,
                List.copyOf(errors));
    }

    /** Recalculates one stock from its stored daily candles. */
    public WriteResult recalculate(Stock stock) {
        List<Candle> candles = priceRepository
                .findByStockIdAndTimeframeOrderByTradeDate(stock.getId(), Timeframe.DAILY).stream()
                .map(StockPrice::toCandle)
                .toList();
        List<IndicatorSnapshot> snapshots = StandardIndicators.calculate(candles);
        return writer.replace(stock.getId(), Timeframe.DAILY, snapshots, AUDITOR, clock.instant());
    }
}
