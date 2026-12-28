package com.stockpulse.screener.repository;

import com.stockpulse.screener.entity.Screen;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScreenRepository extends JpaRepository<Screen, Long> {

    @Query("select s from Screen s where s.userId = :userId order by lower(s.name)")
    List<Screen> findOfUser(@Param("userId") Long userId);

    Optional<Screen> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    /**
     * Whether the user has another screen of this name, ignoring case.
     *
     * @param exceptId the screen being renamed; null when a new screen is created
     */
    @Query("select count(s) > 0 from Screen s where s.userId = :userId and lower(s.name) = lower(:name) "
            + "and (:exceptId is null or s.id <> :exceptId)")
    boolean nameTaken(@Param("userId") Long userId, @Param("name") String name, @Param("exceptId") Long exceptId);
}
