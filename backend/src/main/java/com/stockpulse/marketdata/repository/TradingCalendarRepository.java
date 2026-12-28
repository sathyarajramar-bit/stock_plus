package com.stockpulse.marketdata.repository;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.entity.TradingCalendarEntry;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TradingCalendarRepository extends JpaRepository<TradingCalendarEntry, Long> {

    List<TradingCalendarEntry> findByExchangeAndDateBetweenOrderByDate(Exchange exchange, LocalDate from, LocalDate to);

    Optional<TradingCalendarEntry> findByExchangeAndDate(Exchange exchange, LocalDate date);
}
