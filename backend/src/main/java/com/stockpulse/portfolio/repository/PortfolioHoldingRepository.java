package com.stockpulse.portfolio.repository;

import com.stockpulse.portfolio.entity.PortfolioHolding;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PortfolioHoldingRepository extends JpaRepository<PortfolioHolding, Long> {

    List<PortfolioHolding> findByPortfolioId(Long portfolioId);

    List<PortfolioHolding> findByPortfolioIdIn(Collection<Long> portfolioIds);

    Optional<PortfolioHolding> findByPortfolioIdAndStockId(Long portfolioId, Long stockId);
}
