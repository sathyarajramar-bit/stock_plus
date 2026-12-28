package com.stockpulse.marketdata.repository;

import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketDataSyncRunRepository extends JpaRepository<MarketDataSyncRun, Long> {

    List<MarketDataSyncRun> findByStatus(SyncStatus status);
}
