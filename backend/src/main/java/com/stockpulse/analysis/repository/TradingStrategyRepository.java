package com.stockpulse.analysis.repository;

import com.stockpulse.analysis.entity.TradingStrategy;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TradingStrategyRepository extends JpaRepository<TradingStrategy, Long> {

    List<TradingStrategy> findByActiveTrueOrderByIdAsc();

    List<TradingStrategy> findAllByOrderByIdAsc();

    /** Whether another strategy already has the name, whatever its capitals. */
    @Query("""
            select count(s) > 0 from TradingStrategy s
            where lower(s.name) = lower(:name) and (:exceptId is null or s.id <> :exceptId)
            """)
    boolean nameTaken(@Param("name") String name, @Param("exceptId") Long exceptId);
}
