package com.stockpulse.backtest.repository;

import com.stockpulse.backtest.entity.BacktestTrade;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BacktestTradeRepository extends JpaRepository<BacktestTrade, Long> {

    /** The trades of a result in the order they were closed. */
    Page<BacktestTrade> findByResultIdOrderBySequence(Long resultId, Pageable pageable);
}
