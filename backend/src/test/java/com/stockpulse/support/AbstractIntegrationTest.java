package com.stockpulse.support;

import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Autowired;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/**
 * Base class for tests that need the whole application and a database.
 * One PostgreSQL server is shared by all integration tests of a test run;
 * Flyway builds the schema in it exactly as it does in production.
 */
@SpringBootTest
@AutoConfigureMockMvc
// Tests change the database behind the application's back, so the dashboard cache is off.
// Set here and not as a dynamic property, so that the test of the cache can switch it on.
@TestPropertySource(properties = "stockpulse.cache.dashboard-ttl=0s")
public abstract class AbstractIntegrationTest {

    private static final EmbeddedPostgres POSTGRES = EmbeddedPostgresSupport.startTemporary();

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> EmbeddedPostgresSupport.jdbcUrl(POSTGRES));
        registry.add("spring.datasource.username", () -> EmbeddedPostgresSupport.USERNAME);
        registry.add("spring.datasource.password", () -> "");
        registry.add("stockpulse.security.jwt.secret", () -> TestFixtures.JWT_SECRET);
        // Enough history for the tests, little enough to load in a moment.
        registry.add("stockpulse.market-data.sync.initial-history-days", () -> 120);
        registry.add("stockpulse.market-data.sync.retry-backoff", () -> "10ms");
        // The tests sign in far more often than a person would; the limit has its own test.
        registry.add("stockpulse.security.web.auth-requests-per-minute", () -> 0);
    }

    /** The database is shared by the whole test run, so one sync serves every test that only reads prices. */
    private static final AtomicBoolean MARKET_DATA_LOADED = new AtomicBoolean();

    @Autowired
    private MarketDataSyncService marketDataSyncService;
    @Autowired
    private MarketDataSyncRunRepository marketDataSyncRunRepository;

    /**
     * Makes sure the sample stocks with their prices, indicators, patterns and scores are stored.
     * For tests that need market data to be there but do not test the sync itself.
     */
    protected void requireMarketData() throws InterruptedException {
        if (MARKET_DATA_LOADED.get()) {
            return;
        }
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (!marketDataSyncRunRepository.findByStatus(SyncStatus.RUNNING).isEmpty()) {
            if (Instant.now().isAfter(deadline)) {
                throw new IllegalStateException("A market data sync is still running after a minute");
            }
            Thread.sleep(100);
        }
        MarketDataSyncRun run = marketDataSyncService.start(SyncTrigger.MANUAL, "test", null, null);
        marketDataSyncService.execute(run.getId());
        MARKET_DATA_LOADED.set(true);
    }
}
