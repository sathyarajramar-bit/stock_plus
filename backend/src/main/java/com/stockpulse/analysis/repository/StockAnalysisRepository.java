package com.stockpulse.analysis.repository;

import com.stockpulse.analysis.entity.StockAnalysis;
import com.stockpulse.analysis.entity.TradingStrategy;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.stock.entity.Stock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockAnalysisRepository extends JpaRepository<StockAnalysis, Long> {

    /** The latest day up to {@code asOf} on which a strategy was analysed. */
    @Query("""
            select max(a.tradeDate) from StockAnalysis a
            where a.strategyId = :strategyId and a.timeframe = :timeframe and a.tradeDate <= :asOf
            """)
    Optional<LocalDate> findLastAnalysedDate(@Param("strategyId") Long strategyId,
                                             @Param("timeframe") Timeframe timeframe,
                                             @Param("asOf") LocalDate asOf);

    /** The watchlist of a strategy on a day, in order. */
    @Query("""
            select new com.stockpulse.analysis.repository.StockAnalysisRepository$WithStock(a, s)
            from StockAnalysis a join Stock s on s.id = a.stockId
            where a.strategyId = :strategyId and a.timeframe = :timeframe and a.tradeDate = :tradeDate
              and a.selected = true
            order by a.watchlistRank
            """)
    List<WithStock> findWatchlist(@Param("strategyId") Long strategyId, @Param("timeframe") Timeframe timeframe,
                                  @Param("tradeDate") LocalDate tradeDate);

    /** What a strategy's analysis of one day amounted to. */
    @Query("""
            select new com.stockpulse.analysis.repository.StockAnalysisRepository$DaySummary(
                a.tradeDate, count(a),
                sum(case when a.conditionsMet = true then 1L else 0L end),
                sum(case when a.selected = true then 1L else 0L end))
            from StockAnalysis a
            where a.strategyId = :strategyId and a.timeframe = :timeframe and a.tradeDate = :tradeDate
            group by a.tradeDate
            """)
    Optional<DaySummary> summarize(@Param("strategyId") Long strategyId, @Param("timeframe") Timeframe timeframe,
                                   @Param("tradeDate") LocalDate tradeDate);

    /** The days a strategy was analysed, newest first. */
    @Query(value = """
            select new com.stockpulse.analysis.repository.StockAnalysisRepository$DaySummary(
                a.tradeDate, count(a),
                sum(case when a.conditionsMet = true then 1L else 0L end),
                sum(case when a.selected = true then 1L else 0L end))
            from StockAnalysis a
            where a.strategyId = :strategyId and a.timeframe = :timeframe
            group by a.tradeDate
            order by a.tradeDate desc
            """, countQuery = """
            select count(distinct a.tradeDate) from StockAnalysis a
            where a.strategyId = :strategyId and a.timeframe = :timeframe
            """)
    Page<DaySummary> findDays(@Param("strategyId") Long strategyId, @Param("timeframe") Timeframe timeframe,
                              Pageable pageable);

    /** Everything stored about a stock, newest day first, under the strategies that are still active. */
    @Query(value = """
            select new com.stockpulse.analysis.repository.StockAnalysisRepository$WithStrategy(a, t)
            from StockAnalysis a join TradingStrategy t on t.id = a.strategyId
            where a.stockId = :stockId and a.timeframe = :timeframe and t.active = true
            order by a.tradeDate desc, t.id asc
            """, countQuery = """
            select count(a) from StockAnalysis a join TradingStrategy t on t.id = a.strategyId
            where a.stockId = :stockId and a.timeframe = :timeframe and t.active = true
            """)
    Page<WithStrategy> findOfStock(@Param("stockId") Long stockId, @Param("timeframe") Timeframe timeframe,
                                   Pageable pageable);

    record WithStock(StockAnalysis analysis, Stock stock) {
    }

    record WithStrategy(StockAnalysis analysis, TradingStrategy strategy) {
    }

    /**
     * @param stocksAnalysed stocks with a candle on the day
     * @param conditionsMet  of those, the stocks that met the strategy's conditions
     * @param selected       of those, the stocks on the watchlist
     */
    record DaySummary(LocalDate tradeDate, long stocksAnalysed, long conditionsMet, long selected) {
    }
}
