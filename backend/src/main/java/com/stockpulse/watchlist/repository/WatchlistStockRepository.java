package com.stockpulse.watchlist.repository;

import com.stockpulse.watchlist.entity.WatchlistStock;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WatchlistStockRepository extends JpaRepository<WatchlistStock, Long> {

    /** The stocks of a watchlist in the order they were added. */
    List<WatchlistStock> findByWatchlistIdOrderByCreatedAtAscIdAsc(Long watchlistId);

    Optional<WatchlistStock> findByWatchlistIdAndStockId(Long watchlistId, Long stockId);

    long countByWatchlistId(Long watchlistId);

    /** How many stocks each of a user's watchlists holds; a watchlist without stocks has no row. */
    @Query("""
            select s.watchlistId as watchlistId, count(s) as stocks
            from WatchlistStock s join Watchlist w on w.id = s.watchlistId
            where w.userId = :userId
            group by s.watchlistId
            """)
    List<StockCount> countPerWatchlist(@Param("userId") Long userId);

    /** The ids of the user's watchlists that hold the stock. */
    @Query("""
            select s.watchlistId
            from WatchlistStock s join Watchlist w on w.id = s.watchlistId
            where w.userId = :userId and s.stockId = :stockId
            """)
    List<Long> findWatchlistIdsHolding(@Param("userId") Long userId, @Param("stockId") Long stockId);

    interface StockCount {

        Long getWatchlistId();

        long getStocks();
    }
}
