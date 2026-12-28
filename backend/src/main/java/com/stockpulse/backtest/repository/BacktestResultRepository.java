package com.stockpulse.backtest.repository;

import com.stockpulse.backtest.entity.BacktestResult;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BacktestResultRepository extends JpaRepository<BacktestResult, Long> {

    /** Newest first. */
    @Query("select r from BacktestResult r where r.userId = :userId order by r.createdAt desc, r.id desc")
    Page<BacktestResult> findOfUser(@Param("userId") Long userId, Pageable pageable);

    Optional<BacktestResult> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);
}
