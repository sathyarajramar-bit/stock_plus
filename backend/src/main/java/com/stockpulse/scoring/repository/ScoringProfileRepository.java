package com.stockpulse.scoring.repository;

import com.stockpulse.scoring.entity.ScoringProfileEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScoringProfileRepository extends JpaRepository<ScoringProfileEntity, Long> {

    Optional<ScoringProfileEntity> findByName(String name);
}
