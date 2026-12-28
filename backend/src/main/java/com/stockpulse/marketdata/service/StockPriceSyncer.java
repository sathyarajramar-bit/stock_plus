package com.stockpulse.marketdata.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.marketdata.core.CandleValidator;
import com.stockpulse.marketdata.provider.MarketDataException;
import com.stockpulse.marketdata.provider.MarketDataProvider;
import com.stockpulse.marketdata.repository.StockPriceWriter;
import com.stockpulse.marketdata.repository.StockPriceWriter.WriteResult;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.repository.StockPriceRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Brings the stored daily prices of one stock up to date. A failure here is
 * reported in the result, not thrown, so one bad stock never stops a whole run.
 */
@Service
public class StockPriceSyncer {

    private static final Logger log = LoggerFactory.getLogger(StockPriceSyncer.class);

    private final StockPriceRepository priceRepository;
    private final StockPriceWriter priceWriter;
    private final TradingCalendarService calendar;
    private final Clock clock;
    private final StockPulseProperties.Sync settings;
    private final CandleValidator validator = new CandleValidator();

    public StockPriceSyncer(StockPriceRepository priceRepository, StockPriceWriter priceWriter,
                            TradingCalendarService calendar, Clock clock, StockPulseProperties properties) {
        this.priceRepository = priceRepository;
        this.priceWriter = priceWriter;
        this.calendar = calendar;
        this.clock = clock;
        this.settings = properties.marketData().sync();
    }

    /**
     * @param requestedFrom first day to fetch, or null to continue where the stored history ends
     *                      (or, for a stock without history, to load the configured initial period)
     * @param to            last day to fetch; must not be later than the last completed trading day
     * @param auditor       recorded on the rows written
     */
    public Result sync(Stock stock, MarketDataProvider provider, LocalDate requestedFrom, LocalDate to, String auditor) {
        try {
            LocalDate from = requestedFrom != null ? requestedFrom : nextMissingDay(stock, to);
            if (from.isAfter(to)) {
                return Result.upToDate();
            }
            List<Candle> received = fetchWithRetry(stock, provider, from, to);
            CandleValidator.Result checked = validator.validate(received, to);
            checked.rejected().forEach(rejection -> log.warn("Rejected candle for {} from {}: {} ({})",
                    stock.getSymbol(), provider.id(), rejection.reason(), rejection.candle()));

            WriteResult written = priceWriter.upsert(stock.getId(), Timeframe.DAILY, checked.valid(), provider.id(),
                    auditor, clock.instant());
            int missing = countMissingDays(stock, from, to);
            if (missing > 0) {
                log.warn("{}: {} trading day(s) between {} and {} have no candle", stock.getSymbol(), missing, from, to);
            }
            return new Result(true, written.inserted(), written.updated(), checked.rejected().size(), missing, null);
        } catch (RuntimeException e) {
            log.error("Price sync failed for {}", stock.getSymbol(), e);
            return Result.failed(stock.getSymbol() + ": " + e.getMessage());
        }
    }

    private LocalDate nextMissingDay(Stock stock, LocalDate to) {
        return priceRepository.findLastTradeDate(stock.getId(), Timeframe.DAILY)
                .map(last -> last.plusDays(1))
                .orElseGet(() -> to.minusDays(settings.initialHistoryDays()));
    }

    /**
     * Tries again after a failure the provider calls temporary, waiting longer each
     * time. A permanent failure, or the last attempt failing, is passed on.
     */
    private List<Candle> fetchWithRetry(Stock stock, MarketDataProvider provider, LocalDate from, LocalDate to) {
        for (int attempt = 1; ; attempt++) {
            try {
                return provider.dailyCandles(stock.getExchange(), stock.getSymbol(), from, to);
            } catch (MarketDataException e) {
                if (!e.isRetryable() || attempt >= settings.maxAttempts()) {
                    throw e;
                }
                log.warn("Attempt {} of {} failed for {}: {}", attempt, settings.maxAttempts(), stock.getSymbol(),
                        e.getMessage());
                pause(settings.retryBackoff().multipliedBy(attempt));
            }
        }
    }

    /** Trading days of the range for which, after the sync, still no candle is stored. */
    private int countMissingDays(Stock stock, LocalDate from, LocalDate to) {
        Set<LocalDate> expected = new HashSet<>(calendar.tradingDays(stock.getExchange(), from, to));
        expected.removeAll(priceRepository.findTradeDates(stock.getId(), Timeframe.DAILY, from, to));
        return expected.size();
    }

    private static void pause(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MarketDataException("Interrupted while waiting to retry", false, e);
        }
    }

    /**
     * @param missing trading days in the synced range that still have no candle
     * @param error   why the sync of this stock failed; null on success
     */
    public record Result(boolean success, int inserted, int updated, int rejected, int missing, String error) {

        static Result upToDate() {
            return new Result(true, 0, 0, 0, 0, null);
        }

        static Result failed(String error) {
            return new Result(false, 0, 0, 0, 0, error);
        }
    }
}
