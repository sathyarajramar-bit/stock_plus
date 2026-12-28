package com.stockpulse.analysis.repository;

import com.stockpulse.analysis.entity.AnalysisRun;
import com.stockpulse.analysis.entity.AnalysisStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalysisRunRepository extends JpaRepository<AnalysisRun, Long> {

    List<AnalysisRun> findByStatus(AnalysisStatus status);
}
