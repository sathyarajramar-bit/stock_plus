package com.stockpulse.scoring.repository;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.scoring.core.Classification;
import com.stockpulse.scoring.entity.StockScore;
import com.stockpulse.stock.entity.Stock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockScoreRepository extends JpaRepository<StockScore, Long> {

    Optional<StockScore> findFirstByStockIdAndProfileIdAndTimeframeAndTradeDateLessThanEqualOrderByTradeDateDesc(
            Long stockId, Long profileId, Timeframe timeframe, LocalDate asOf);

    List<StockScore> findByStockIdAndProfileIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
            Long stockId, Long profileId, Timeframe timeframe, LocalDate from, LocalDate to);

    /** The most recent score of each given stock. */
    @Query(value = """
            select distinct on (c.stock_id) c.*
            from stock_scores c
            where c.stock_id in (:stockIds) and c.profile_id = :profileId and c.timeframe = 'DAILY'
            order by c.stock_id, c.trade_date desc
            """, nativeQuery = true)
    List<StockScore> findLatestDailyOfStocks(@Param("stockIds") Collection<Long> stockIds,
                                             @Param("profileId") Long profileId);

    /** The scores of several stocks on one day. */
    List<StockScore> findByStockIdInAndProfileIdAndTimeframeAndTradeDate(
            Collection<Long> stockIds, Long profileId, Timeframe timeframe, LocalDate tradeDate);

    /** The latest day up to {@code asOf} on which an active stock of the exchange has a score. */
    @Query("""
            select max(c.tradeDate) from StockScore c join Stock s on s.id = c.stockId
            where s.exchange = :exchange and s.active = true and c.profileId = :profileId
              and c.timeframe = :timeframe and c.tradeDate <= :asOf
            """)
    Optional<LocalDate> findLastScoredDate(@Param("exchange") Exchange exchange, @Param("profileId") Long profileId,
                                           @Param("timeframe") Timeframe timeframe, @Param("asOf") LocalDate asOf);

    /**
     * The scores of the active stocks of an exchange on one day, highest first.
     *
     * @param classifications the classifications to include; pass all of them for no restriction
     */
    @Query(value = """
            select new com.stockpulse.scoring.repository.StockScoreRepository$Ranked(c, s)
            from StockScore c join Stock s on s.id = c.stockId
            where s.exchange = :exchange and s.active = true and c.profileId = :profileId
              and c.timeframe = :timeframe and c.tradeDate = :tradeDate
              and c.classification in :classifications
            order by c.score desc, s.symbol asc
            """, countQuery = """
            select count(c)
            from StockScore c join Stock s on s.id = c.stockId
            where s.exchange = :exchange and s.active = true and c.profileId = :profileId
              and c.timeframe = :timeframe and c.tradeDate = :tradeDate
              and c.classification in :classifications
            """)
    Page<Ranked> rank(@Param("exchange") Exchange exchange, @Param("profileId") Long profileId,
                      @Param("timeframe") Timeframe timeframe, @Param("tradeDate") LocalDate tradeDate,
                      @Param("classifications") Collection<Classification> classifications, Pageable pageable);

    /** How many active stocks of an exchange fall into each classification on one day. */
    @Query("""
            select new com.stockpulse.scoring.repository.StockScoreRepository$ClassificationCount(
                c.classification, count(c))
            from StockScore c join Stock s on s.id = c.stockId
            where s.exchange = :exchange and s.active = true and c.profileId = :profileId
              and c.timeframe = :timeframe and c.tradeDate = :tradeDate
            group by c.classification
            """)
    List<ClassificationCount> countByClassification(@Param("exchange") Exchange exchange,
                                                    @Param("profileId") Long profileId,
                                                    @Param("timeframe") Timeframe timeframe,
                                                    @Param("tradeDate") LocalDate tradeDate);

    /** A score together with the stock it belongs to. */
    record Ranked(StockScore score, Stock stock) {
    }

    record ClassificationCount(Classification classification, long stocks) {
    }
}
