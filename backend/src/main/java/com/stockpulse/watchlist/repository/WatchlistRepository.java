package com.stockpulse.watchlist.repository;

import com.stockpulse.watchlist.entity.Watchlist;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WatchlistRepository extends JpaRepository<Watchlist, Long> {

    @Query("select w from Watchlist w where w.userId = :userId order by lower(w.name)")
    List<Watchlist> findOfUser(@Param("userId") Long userId);

    Optional<Watchlist> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    /**
     * Whether the user has another watchlist of this name, ignoring case.
     *
     * @param exceptId the watchlist being renamed; null when a new one is created
     */
    @Query("select count(w) > 0 from Watchlist w where w.userId = :userId and lower(w.name) = lower(:name) "
            + "and (:exceptId is null or w.id <> :exceptId)")
    boolean nameTaken(@Param("userId") Long userId, @Param("name") String name, @Param("exceptId") Long exceptId);
}
