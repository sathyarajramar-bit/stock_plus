package com.stockpulse.portfolio.repository;

import com.stockpulse.portfolio.entity.PortfolioTransaction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortfolioTransactionRepository extends JpaRepository<PortfolioTransaction, Long> {

    /** The trades of one stock in the order they are replayed: by day, then as entered. */
    List<PortfolioTransaction> findByPortfolioIdAndStockIdOrderByTradeDateAscIdAsc(Long portfolioId, Long stockId);

    /** Newest first. */
    @Query("select t from PortfolioTransaction t where t.portfolioId = :portfolioId "
            + "order by t.tradeDate desc, t.id desc")
    Page<PortfolioTransaction> findRecent(@Param("portfolioId") Long portfolioId, Pageable pageable);

    Optional<PortfolioTransaction> findByIdAndPortfolioId(Long id, Long portfolioId);

    long countByPortfolioId(Long portfolioId);
}
