package com.stockpulse.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.analysis.event.AnalysisFinishedEvent;
import com.stockpulse.common.cache.CacheConfig;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.dashboard.dto.DashboardResponse;
import com.stockpulse.dashboard.service.DashboardService;
import com.stockpulse.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** The dashboard cache, switched on (the other integration tests run with it off). */
@TestPropertySource(properties = "stockpulse.cache.dashboard-ttl=10m")
class DashboardCacheIntegrationTest extends AbstractIntegrationTest {

    private static final String RENAMED = "Renamed For The Cache Test Ltd";

    @Autowired
    private DashboardService dashboardService;
    @Autowired
    private CacheManager cacheManager;
    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private JsonMapper jsonMapper;

    private Long stockId;
    private String originalName;

    @BeforeEach
    void setUp() throws Exception {
        requireMarketData();
        cacheManager.getCache(DashboardService.CACHE).clear();
    }

    @AfterEach
    void restore() {
        if (stockId != null) {
            jdbcTemplate.update("update stocks set name = ? where id = ?", originalName, stockId);
        }
        cacheManager.getCache(DashboardService.CACHE).clear();
    }

    @Test
    void aDashboardIsCalculatedOnceAndServedUntilAnAnalysisFinishes() {
        DashboardResponse first = dashboardService.get(Exchange.NSE);
        String symbol = first.gainers().get(0).symbol();
        renameStock(symbol);

        // Served from the cache: the change made behind the application's back is not seen.
        assertThat(dashboardService.get(Exchange.NSE)).isSameAs(first);

        events.publishEvent(new AnalysisFinishedEvent(0L, first.tradeDate(), false));

        DashboardResponse afterwards = dashboardService.get(Exchange.NSE);
        assertThat(afterwards.gainers().get(0).symbol()).isEqualTo(symbol);
        assertThat(afterwards.gainers().get(0).name()).isEqualTo(RENAMED);
    }

    @Test
    void eachExchangeHasItsOwnEntry() {
        DashboardResponse nse = dashboardService.get(Exchange.NSE);
        DashboardResponse bse = dashboardService.get(Exchange.BSE);

        assertThat(bse).isNotSameAs(nse);
        assertThat(dashboardService.get(Exchange.BSE)).isSameAs(bse);
        assertThat(dashboardService.get(Exchange.NSE)).isSameAs(nse);
    }

    /** What a shared store (Redis) would hold: the dashboard as JSON, read back unchanged. */
    @Test
    void aDashboardSurvivesBeingWrittenToASharedStore() {
        DashboardResponse dashboard = dashboardService.get(Exchange.NSE);
        RedisSerializer<DashboardResponse> serializer =
                CacheConfig.valueSerializer(jsonMapper, DashboardResponse.class);

        byte[] stored = serializer.serialize(dashboard);

        assertThat(dashboard.gainers()).isNotEmpty();
        assertThat(serializer.deserialize(stored)).isEqualTo(dashboard);
    }

    private void renameStock(String symbol) {
        stockId = jdbcTemplate.queryForObject("select id from stocks where symbol = ?", Long.class, symbol);
        originalName = jdbcTemplate.queryForObject("select name from stocks where id = ?", String.class, stockId);
        jdbcTemplate.update("update stocks set name = ? where id = ?", RENAMED, stockId);
    }
}
