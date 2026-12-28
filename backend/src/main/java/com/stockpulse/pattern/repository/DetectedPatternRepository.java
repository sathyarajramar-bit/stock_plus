package com.stockpulse.pattern.repository;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.entity.DetectedPattern;
import com.stockpulse.stock.entity.Stock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DetectedPatternRepository extends JpaRepository<DetectedPattern, Long> {

    List<DetectedPattern> findByStockIdAndTimeframeAndDetectedDateBetweenOrderByDetectedDateAscPatternAsc(
            Long stockId, Timeframe timeframe, LocalDate from, LocalDate to);

    List<DetectedPattern> findByStockIdInAndTimeframeAndDetectedDateBetween(
            Collection<Long> stockIds, Timeframe timeframe, LocalDate from, LocalDate to);

    List<DetectedPattern> findByStockIdAndTimeframe(Long stockId, Timeframe timeframe);

    /**
     * Patterns of all active stocks of an exchange that completed in a period,
     * newest first.
     *
     * @param patterns the patterns to include; pass all of them for no restriction
     */
    @Query(value = """
            select new com.stockpulse.pattern.repository.DetectedPatternRepository$Detection(d, s)
            from DetectedPattern d join Stock s on s.id = d.stockId
            where s.exchange = :exchange and s.active = true and d.timeframe = :timeframe
              and d.detectedDate between :from and :to
              and d.pattern in :patterns
            order by d.detectedDate desc, s.symbol asc, d.pattern asc
            """, countQuery = """
            select count(d)
            from DetectedPattern d join Stock s on s.id = d.stockId
            where s.exchange = :exchange and s.active = true and d.timeframe = :timeframe
              and d.detectedDate between :from and :to
              and d.pattern in :patterns
            """)
    Page<Detection> scan(@Param("exchange") Exchange exchange, @Param("timeframe") Timeframe timeframe,
                         @Param("from") LocalDate from, @Param("to") LocalDate to,
                         @Param("patterns") Collection<CandlestickPattern> patterns, Pageable pageable);

    /** A detection together with the stock it belongs to. */
    record Detection(DetectedPattern pattern, Stock stock) {
    }
}
