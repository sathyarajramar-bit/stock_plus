package com.stockpulse.indicator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.core.IndicatorSnapshot;
import com.stockpulse.indicator.core.StandardIndicators;
import com.stockpulse.indicator.entity.TechnicalIndicator;
import com.stockpulse.indicator.repository.TechnicalIndicatorRepository;
import com.stockpulse.indicator.service.IndicatorCalculationService;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.stock.entity.Stock;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.service.StockService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Indicators end to end: calculated after a sync, stored in PostgreSQL, read through the API. */
class IndicatorIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private MarketDataSyncService syncService;
    @Autowired
    private MarketDataSyncRunRepository runRepository;
    @Autowired
    private IndicatorCalculationService calculationService;
    @Autowired
    private TechnicalIndicatorRepository indicatorRepository;
    @Autowired
    private StockPriceRepository priceRepository;
    @Autowired
    private StockService stockService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String userToken;
    private String adminToken;
    private Long infyId;

    @BeforeEach
    void setUp() throws Exception {
        userToken = signIn(List.of(RoleName.USER));
        adminToken = signIn(List.of(RoleName.USER, RoleName.ADMIN));
        awaitNoRunningSync();
        // A sync brings prices and, through its finished event, the indicators up to date.
        runSync();
        infyId = jdbcTemplate.queryForObject("select id from stocks where symbol = 'INFY'", Long.class);
    }

    @Test
    void aSyncLeavesIndicatorsForEveryStoredCandle() {
        assertThat(count("select count(*) from technical_indicators"))
                .isEqualTo(count("select count(*) from stock_prices"))
                .isPositive();
        assertThat(count("""
                select count(*) from stock_prices p
                where not exists (select 1 from technical_indicators i
                                  where i.stock_id = p.stock_id and i.timeframe = p.timeframe
                                    and i.trade_date = p.trade_date)
                """)).isZero();
    }

    @Test
    void storedValuesAreExactlyWhatTheCalculatorsGiveForTheStoredCandles() {
        List<Candle> candles = candles(infyId);
        List<IndicatorSnapshot> expected = StandardIndicators.calculate(candles);

        List<TechnicalIndicator> stored = indicatorRepository
                .findByStockIdAndTimeframeAndTradeDateBetweenOrderByTradeDate(infyId, Timeframe.DAILY,
                        candles.get(0).date(), candles.get(candles.size() - 1).date());

        assertThat(stored).hasSameSizeAs(expected);
        for (int i = 0; i < expected.size(); i++) {
            IndicatorSnapshot snapshot = expected.get(i);
            TechnicalIndicator row = stored.get(i);
            assertThat(row.getTradeDate()).isEqualTo(snapshot.date());
            assertSame(row.getSma20(), snapshot.sma20(), "sma20", snapshot.date());
            assertSame(row.getSma50(), snapshot.sma50(), "sma50", snapshot.date());
            assertSame(row.getSma200(), snapshot.sma200(), "sma200", snapshot.date());
            assertSame(row.getEma20(), snapshot.ema20(), "ema20", snapshot.date());
            assertSame(row.getEma50(), snapshot.ema50(), "ema50", snapshot.date());
            assertSame(row.getRsi14(), snapshot.rsi14(), "rsi14", snapshot.date());
            assertSame(row.getMacd(), snapshot.macd(), "macd", snapshot.date());
            assertSame(row.getMacdSignal(), snapshot.macdSignal(), "macdSignal", snapshot.date());
            assertSame(row.getMacdHistogram(), snapshot.macdHistogram(), "macdHistogram", snapshot.date());
            assertSame(row.getBollingerUpper(), snapshot.bollingerUpper(), "bollingerUpper", snapshot.date());
            assertSame(row.getBollingerMiddle(), snapshot.bollingerMiddle(), "bollingerMiddle", snapshot.date());
            assertSame(row.getBollingerLower(), snapshot.bollingerLower(), "bollingerLower", snapshot.date());
            assertSame(row.getAtr14(), snapshot.atr14(), "atr14", snapshot.date());
            assertSame(row.getStochasticK(), snapshot.stochasticK(), "stochasticK", snapshot.date());
            assertSame(row.getStochasticD(), snapshot.stochasticD(), "stochasticD", snapshot.date());
            assertSame(row.getAverageVolume20(), snapshot.averageVolume20(), "averageVolume20", snapshot.date());
        }
        // The test history is long enough for everything except the 200-day average.
        TechnicalIndicator last = stored.get(stored.size() - 1);
        assertThat(last.getSma50()).isNotNull();
        assertThat(last.getMacdSignal()).isNotNull();
        assertThat(last.getSma200()).isNull();
    }

    @Test
    void recalculatingChangesNothing() throws Exception {
        int versionsBefore = count("select coalesce(sum(version), 0) from technical_indicators");

        authorized(post("/api/v1/admin/indicators/recalculate"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocksTotal").value(33))
                .andExpect(jsonPath("$.data.stocksSucceeded").value(33))
                .andExpect(jsonPath("$.data.stocksFailed").value(0))
                .andExpect(jsonPath("$.data.rowsInserted").value(0))
                .andExpect(jsonPath("$.data.rowsUpdated").value(0))
                .andExpect(jsonPath("$.data.rowsDeleted").value(0));

        assertThat(count("select coalesce(sum(version), 0) from technical_indicators")).isEqualTo(versionsBefore);
    }

    @Test
    void recalculationIsForAdministratorsOnly() throws Exception {
        authorized(post("/api/v1/admin/indicators/recalculate"), userToken).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/indicators/recalculate")).andExpect(status().isUnauthorized());
    }

    @Test
    void aCorrectedPriceChangesTheIndicatorsFromThatDayOnAndNoneBefore() {
        List<LocalDate> days = jdbcTemplate.queryForList(
                "select trade_date from stock_prices where stock_id = ? order by trade_date desc limit 10",
                LocalDate.class, infyId);
        LocalDate corrected = days.get(9);
        int versionsBefore = versionsBefore(corrected);
        BigDecimal rsiBefore = rsiOn(corrected);
        // Close moved to the day's high: still a valid candle, but a different close.
        int changed = jdbcTemplate.update("update stock_prices set close_price = high_price "
                + "where stock_id = ? and trade_date = ? and close_price <> high_price", infyId, corrected);
        assertThat(changed).isEqualTo(1);
        try {
            var result = calculationService.recalculate(stock());

            assertThat(result.updated()).isEqualTo(10);
            assertThat(result.inserted()).isZero();
            assertThat(versionsBefore(corrected)).isEqualTo(versionsBefore);
            assertThat(rsiOn(corrected)).isGreaterThan(rsiBefore);
        } finally {
            // The provider's candle wins again, and the sync's follow-up restores the indicators.
            MarketDataSyncRun restore = syncService.start(SyncTrigger.MANUAL, "test", corrected, null);
            syncService.execute(restore.getId());
        }
        assertThat(rsiOn(corrected)).isEqualByComparingTo(rsiBefore);
    }

    @Test
    void indicatorsDoNotOutliveTheirCandle() {
        LocalDate lastDay = jdbcTemplate.queryForObject(
                "select max(trade_date) from stock_prices where stock_id = ?", LocalDate.class, infyId);
        jdbcTemplate.update("delete from stock_prices where stock_id = ? and trade_date = ?", infyId, lastDay);
        try {
            var result = calculationService.recalculate(stock());

            assertThat(result.deleted()).isEqualTo(1);
            assertThat(result.updated()).isZero();
            assertThat(indicatorRepository.findFirstByStockIdAndTimeframeOrderByTradeDateDesc(infyId, Timeframe.DAILY))
                    .get().extracting(TechnicalIndicator::getTradeDate).isNotEqualTo(lastDay);
        } finally {
            runSync();
        }
        assertThat(indicatorRepository.findFirstByStockIdAndTimeframeOrderByTradeDateDesc(infyId, Timeframe.DAILY))
                .get().extracting(TechnicalIndicator::getTradeDate).isEqualTo(lastDay);
    }

    @Test
    void seriesEndpointReturnsTheRangeOldestFirstWithItsParameters() throws Exception {
        List<Candle> candles = candles(infyId);
        LocalDate to = candles.get(candles.size() - 1).date();
        LocalDate from = to.minusDays(13);

        String body = authorized(get("/api/v1/stocks/INFY/indicators")
                .param("from", from.toString()).param("to", to.toString()), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("INFY"))
                .andExpect(jsonPath("$.data.exchange").value("NSE"))
                .andExpect(jsonPath("$.data.timeframe").value("DAILY"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.parameters.rsiPeriod").value(14))
                .andExpect(jsonPath("$.data.parameters.macdSlow").value(26))
                .andExpect(jsonPath("$.data.parameters.bollingerMultiplier").value(2))
                .andExpect(jsonPath("$.data.points[0].rsi14").isNumber())
                .andExpect(jsonPath("$.data.points[0].bollingerUpper").isNumber())
                .andExpect(jsonPath("$.data.points[0].sma200").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        List<String> dates = JsonPath.read(body, "$.data.points[*].date");
        assertThat(dates).hasSize(10).isSorted();
        assertThat(dates.get(9)).isEqualTo(to.toString());

        IndicatorSnapshot expectedLast = StandardIndicators.calculate(candles).get(candles.size() - 1);
        assertThat(new BigDecimal(JsonPath.read(body, "$.data.points[9].sma20").toString()))
                .isEqualByComparingTo(expectedLast.sma20());
        assertThat(new BigDecimal(JsonPath.read(body, "$.data.points[9].macdHistogram").toString()))
                .isEqualByComparingTo(expectedLast.macdHistogram());
    }

    @Test
    void latestEndpointGivesTheMostRecentDayWithItsClose() throws Exception {
        List<Candle> candles = candles(infyId);
        Candle lastCandle = candles.get(candles.size() - 1);

        String body = authorized(get("/api/v1/stocks/infy/indicators/latest"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("INFY"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.indicators.date").value(lastCandle.date().toString()))
                .andExpect(jsonPath("$.data.volume").value(lastCandle.volume()))
                .andExpect(jsonPath("$.data.parameters.smaLong").value(200))
                .andReturn().getResponse().getContentAsString();

        assertThat(new BigDecimal(JsonPath.read(body, "$.data.close").toString()))
                .isEqualByComparingTo(lastCandle.close());
    }

    @Test
    void indicatorEndpointsFollowTheUsualRules() throws Exception {
        mockMvc.perform(get("/api/v1/stocks/INFY/indicators")).andExpect(status().isUnauthorized());
        authorized(get("/api/v1/stocks/NOSUCH/indicators"), userToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        authorized(get("/api/v1/stocks/NOSUCH/indicators/latest"), userToken).andExpect(status().isNotFound());
        authorized(get("/api/v1/stocks/INFY/indicators").param("from", "2026-03-10").param("to", "2026-03-01"),
                userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(get("/api/v1/stocks/INFY/indicators").param("from", "2010-01-01").param("to", "2026-03-01"),
                userToken).andExpect(status().isBadRequest());
    }

    // --- helpers -------------------------------------------------------------------------------

    private static void assertSame(BigDecimal stored, BigDecimal expected, String name, LocalDate date) {
        if (expected == null) {
            assertThat(stored).as("%s on %s", name, date).isNull();
        } else {
            assertThat(stored).as("%s on %s", name, date).isEqualByComparingTo(expected);
        }
    }

    private List<Candle> candles(Long stockId) {
        return priceRepository.findByStockIdAndTimeframeOrderByTradeDate(stockId, Timeframe.DAILY).stream()
                .map(StockPrice::toCandle).toList();
    }

    private Stock stock() {
        return stockService.getStock(Exchange.NSE, "INFY");
    }

    /** Sum of the row versions before a day: unchanged when none of those rows was rewritten. */
    private int versionsBefore(LocalDate day) {
        Integer sum = jdbcTemplate.queryForObject("select coalesce(sum(version), 0) from technical_indicators "
                + "where stock_id = ? and trade_date < ?", Integer.class, infyId, day);
        return sum == null ? 0 : sum;
    }

    private BigDecimal rsiOn(LocalDate day) {
        return jdbcTemplate.queryForObject(
                "select rsi_14 from technical_indicators where stock_id = ? and trade_date = ?", BigDecimal.class,
                infyId, day);
    }

    private void runSync() {
        MarketDataSyncRun run = syncService.start(SyncTrigger.MANUAL, "test", null, null);
        syncService.execute(run.getId());
        assertThat(runRepository.findById(run.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.SUCCESS);
    }

    private void awaitNoRunningSync() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (!runRepository.findByStatus(SyncStatus.RUNNING).isEmpty()) {
            assertThat(Instant.now()).as("a sync is still running after 60 seconds").isBefore(deadline);
            Thread.sleep(100);
        }
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private String signIn(List<RoleName> roles) throws Exception {
        String email = "ind-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Indicator Tester", roles);
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
