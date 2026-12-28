package com.stockpulse.marketdata.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.core.TradingDayRule;
import com.stockpulse.marketdata.dto.CalendarEntryRequest;
import com.stockpulse.marketdata.dto.CalendarEntryResponse;
import com.stockpulse.marketdata.entity.TradingCalendarEntry;
import com.stockpulse.marketdata.repository.TradingCalendarRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers "does the market trade on this date?" for the whole application.
 * Weekends are closed by rule; holidays and special sessions are whatever an
 * administrator has entered. No holiday list is built in: holidays are
 * announced by the exchange each year and must come from there.
 */
@Service
public class TradingCalendarService {

    /** How far back the last completed trading day is searched for; covers any closure. */
    private static final int LOOKBACK_DAYS = 31;

    private final TradingCalendarRepository repository;
    private final Clock clock;
    private final StockPulseProperties.Market market;

    public TradingCalendarService(TradingCalendarRepository repository, Clock clock, StockPulseProperties properties) {
        this.repository = repository;
        this.clock = clock;
        this.market = properties.market();
    }

    @Transactional(readOnly = true)
    public Set<LocalDate> tradingDays(Exchange exchange, LocalDate from, LocalDate to) {
        return TradingDayRule.tradingDays(from, to, exceptions(exchange, from, to));
    }

    /** The latest day for which a final daily candle can exist right now. */
    @Transactional(readOnly = true)
    public LocalDate lastCompletedTradingDay(Exchange exchange) {
        LocalDateTime now = LocalDateTime.now(clock.withZone(market.zone()));
        LocalDate today = now.toLocalDate();
        Map<LocalDate, Boolean> exceptions = exceptions(exchange, today.minusDays(LOOKBACK_DAYS), today);
        return TradingDayRule.lastCompletedTradingDay(now, market.closeTime(),
                date -> TradingDayRule.isTradingDay(date, exceptions));
    }

    @Transactional(readOnly = true)
    public List<CalendarEntryResponse> listEntries(Exchange exchange, int year) {
        return repository.findByExchangeAndDateBetweenOrderByDate(
                        exchange, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
                .stream().map(CalendarEntryResponse::from).toList();
    }

    /** Creates the entry for a date, or replaces it. */
    @Transactional
    public CalendarEntryResponse saveEntry(Exchange exchange, LocalDate date, CalendarEntryRequest request) {
        TradingCalendarEntry entry = repository.findByExchangeAndDate(exchange, date)
                .map(existing -> {
                    existing.update(request.tradingDay(), request.description());
                    return existing;
                })
                .orElseGet(() -> new TradingCalendarEntry(exchange, date, request.tradingDay(), request.description()));
        return CalendarEntryResponse.from(repository.saveAndFlush(entry));
    }

    /** Removes the entry, so the date follows the weekday rule again. */
    @Transactional
    public void deleteEntry(Exchange exchange, LocalDate date) {
        TradingCalendarEntry entry = repository.findByExchangeAndDate(exchange, date)
                .orElseThrow(() -> new ResourceNotFoundException("Calendar entry", exchange + " " + date));
        repository.delete(entry);
    }

    private Map<LocalDate, Boolean> exceptions(Exchange exchange, LocalDate from, LocalDate to) {
        return repository.findByExchangeAndDateBetweenOrderByDate(exchange, from, to).stream()
                .collect(Collectors.toMap(TradingCalendarEntry::getDate, TradingCalendarEntry::isTradingDay));
    }
}
