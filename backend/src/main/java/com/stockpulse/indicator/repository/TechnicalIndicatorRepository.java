package com.stockpulse.indicator.repository;

import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.entity.TechnicalIndicator;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechnicalIndicatorRepository extends JpaRepository<TechnicalIndicator, Long> {

    List<TechnicalIndicator> findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
            Long stockId, Timeframe timeframe, LocalDate from, LocalDate to);

    /** The indicators of several stocks on several days: what a screen of the whole market reads. */
    List<TechnicalIndicator> findByStockIdInAndTimeframeAndTradeDateIn(
            Collection<Long> stockIds, Timeframe timeframe, Collection<LocalDate> tradeDates);

    List<TechnicalIndicator> findByStockIdAndTimeframe(Long stockId, Timeframe timeframe);

    Optional<TechnicalIndicator> findFirstByStockIdAndTimeframeOrderByTradeDateDesc(Long stockId, Timeframe timeframe);
}
