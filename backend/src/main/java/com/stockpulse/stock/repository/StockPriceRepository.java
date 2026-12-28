package com.stockpulse.stock.repository;

import com.stockpulse.common.market.Timeframe;
import com.stockpulse.stock.entity.StockPrice;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockPriceRepository extends JpaRepository<StockPrice, Long> {

    List<StockPrice> findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(
            Long stockId, Timeframe timeframe, LocalDate from, LocalDate to);

    List<StockPrice> findByStockIdAndTimeframeOrderByTradeDate(Long stockId, Timeframe timeframe);

    boolean existsByStockIdAndTimeframeAndDataSource(Long stockId, Timeframe timeframe, String dataSource);

    /**
     * The two most recent daily candles of each given stock, newest first per stock.
     * Two, because a price change needs the previous close as well.
     */
    @Query(value = """
            select *
            from (select p.*, row_number() over (partition by p.stock_id order by p.trade_date desc) as recency
                  from stock_prices p
                  where p.stock_id in (:stockIds) and p.timeframe = 'DAILY') ranked
            where ranked.recency <= 2
            order by ranked.stock_id, ranked.trade_date desc
            """, nativeQuery = true)
    List<StockPrice> findLatestTwoDaily(@Param("stockIds") Collection<Long> stockIds);

    /**
     * The most recent daily candles of each given stock up to a day, newest first per stock.
     *
     * @param since earliest day to consider; it only bounds the search and must lie far enough
     *              back for {@code limit} trading days to fit between it and {@code asOf}
     * @param limit candles per stock
     */
    @Query(value = """
            select *
            from (select p.*, row_number() over (partition by p.stock_id order by p.trade_date desc) as recency
                  from stock_prices p
                  where p.stock_id in (:stockIds) and p.timeframe = 'DAILY'
                    and p.trade_date between :since and :asOf) ranked
            where ranked.recency <= :limit
            order by ranked.stock_id, ranked.trade_date desc
            """, nativeQuery = true)
    List<StockPrice> findRecentDaily(@Param("stockIds") Collection<Long> stockIds, @Param("since") LocalDate since,
                                     @Param("asOf") LocalDate asOf, @Param("limit") int limit);

    /** The latest day up to {@code asOf} on which any of the given stocks has a candle. */
    @Query("select max(p.tradeDate) from StockPrice p where p.stockId in :stockIds and p.timeframe = :timeframe "
            + "and p.tradeDate <= :asOf")
    Optional<LocalDate> findLastTradeDateUpTo(@Param("stockIds") Collection<Long> stockIds,
                                              @Param("timeframe") Timeframe timeframe,
                                              @Param("asOf") LocalDate asOf);

    @Query("select max(p.tradeDate) from StockPrice p where p.stockId = :stockId and p.timeframe = :timeframe")
    Optional<LocalDate> findLastTradeDate(@Param("stockId") Long stockId, @Param("timeframe") Timeframe timeframe);

    @Query("select min(p.tradeDate) from StockPrice p where p.stockId = :stockId and p.timeframe = :timeframe")
    Optional<LocalDate> findFirstTradeDate(@Param("stockId") Long stockId, @Param("timeframe") Timeframe timeframe);

    @Query("select p.tradeDate from StockPrice p where p.stockId = :stockId and p.timeframe = :timeframe "
            + "and p.tradeDate between :from and :to")
    List<LocalDate> findTradeDates(@Param("stockId") Long stockId, @Param("timeframe") Timeframe timeframe,
                                   @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select new com.stockpulse.stock.repository.StockPriceRepository$PriceRange(max(p.high), min(p.low)) "
            + "from StockPrice p where p.stockId = :stockId and p.timeframe = :timeframe "
            + "and p.tradeDate between :from and :to")
    PriceRange findPriceRange(@Param("stockId") Long stockId, @Param("timeframe") Timeframe timeframe,
                              @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Highest high and lowest low of a period; both null when the period has no candles. */
    record PriceRange(BigDecimal high, BigDecimal low) {
    }
}
