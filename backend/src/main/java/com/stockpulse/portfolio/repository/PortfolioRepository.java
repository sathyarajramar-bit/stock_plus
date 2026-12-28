package com.stockpulse.portfolio.repository;

import com.stockpulse.portfolio.entity.Portfolio;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {

    @Query("select p from Portfolio p where p.userId = :userId order by lower(p.name)")
    List<Portfolio> findOfUser(@Param("userId") Long userId);

    Optional<Portfolio> findByIdAndUserId(Long id, Long userId);

    /**
     * The user's portfolio, locked until the transaction ends. Changes to a portfolio's trades
     * take this lock, so that two of them cannot both work from the same earlier state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Portfolio p where p.id = :id and p.userId = :userId")
    Optional<Portfolio> findForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    long countByUserId(Long userId);

    /**
     * Whether the user has another portfolio of this name, ignoring case.
     *
     * @param exceptId the portfolio being renamed; null when a new one is created
     */
    @Query("select count(p) > 0 from Portfolio p where p.userId = :userId and lower(p.name) = lower(:name) "
            + "and (:exceptId is null or p.id <> :exceptId)")
    boolean nameTaken(@Param("userId") Long userId, @Param("name") String name, @Param("exceptId") Long exceptId);
}
