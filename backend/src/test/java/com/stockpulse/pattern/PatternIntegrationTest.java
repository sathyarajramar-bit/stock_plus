package com.stockpulse.pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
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
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.CandlestickPatternDetector;
import com.stockpulse.pattern.core.PatternMatch;
import com.stockpulse.pattern.entity.DetectedPattern;
import com.stockpulse.pattern.repository.DetectedPatternRepository;
import com.stockpulse.pattern.service.PatternDetectionService;
import com.stockpulse.stock.entity.StockPrice;
import com.stockpulse.stock.repository.StockPriceRepository;
import com.stockpulse.stock.service.StockService;
import com.stockpulse.support.AbstractIntegrationTest;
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

/** Patterns end to end: detected after a sync, stored in PostgreSQL, read through the API. */
class PatternIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final LocalDate FAR_PAST = LocalDate.of(2000, 1, 1);
    private static final LocalDate FAR_FUTURE = LocalDate.of(2100, 1, 1);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private MarketDataSyncService syncService;
    @Autowired
    private MarketDataSyncRunRepository runRepository;
    @Autowired
    private PatternDetectionService detectionService;
    @Autowired
    private DetectedPatternRepository patternRepository;
    @Autowired
    private StockPriceRepository priceRepository;
    @Autowired
    private StockService stockService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String userToken;
    private String adminToken;
    private Long infyId;
    private LocalDate firstDay;
    private LocalDate lastDay;

    @BeforeEach
    void setUp() throws Exception {
        userToken = signIn(List.of(RoleName.USER));
        adminToken = signIn(List.of(RoleName.USER, RoleName.ADMIN));
        awaitNoRunningSync();
        // A sync brings prices and, through its finished event, the patterns up to date.
        runSync();
        infyId = jdbcTemplate.queryForObject("select id from stocks where symbol = 'INFY'", Long.class);
        firstDay = jdbcTemplate.queryForObject("select min(trade_date) from stock_prices", LocalDate.class);
        lastDay = jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class);
    }

    @Test
    void aSyncStoresExactlyWhatTheDetectorFindsInTheStoredCandles() {
        List<PatternMatch> expected = CandlestickPatternDetector.detect(candles(infyId));

        List<DetectedPattern> stored = storedFor(infyId);

        assertThat(expected).isNotEmpty();
        assertThat(stored)
                .extracting(DetectedPattern::getPattern, DetectedPattern::getStartDate,
                        DetectedPattern::getDetectedDate, DetectedPattern::getExplanation)
                .containsExactlyInAnyOrderElementsOf(expected.stream()
                        .map(match -> tuple(match.pattern(), match.startDate(), match.endDate(), match.explanation()))
                        .toList());
        assertThat(stored).allSatisfy(row -> {
            assertThat(row.getDirection()).isEqualTo(row.getPattern().direction());
            assertThat(row.getTimeframe()).isEqualTo(Timeframe.DAILY);
        });
    }

    @Test
    void theSampleHistoryContainsSeveralKindsOfPattern() {
        Integer kinds = jdbcTemplate.queryForObject("select count(distinct pattern) from detected_patterns",
                Integer.class);

        assertThat(kinds).isGreaterThanOrEqualTo(4);
    }

    @Test
    void detectingAgainChangesNothing() throws Exception {
        int rowsBefore = count("select count(*) from detected_patterns");
        int versionsBefore = count("select coalesce(sum(version), 0) from detected_patterns");

        authorized(post("/api/v1/admin/patterns/detect"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocksTotal").value(33))
                .andExpect(jsonPath("$.data.stocksSucceeded").value(33))
                .andExpect(jsonPath("$.data.stocksFailed").value(0))
                .andExpect(jsonPath("$.data.patternsAdded").value(0))
                .andExpect(jsonPath("$.data.patternsChanged").value(0))
                .andExpect(jsonPath("$.data.patternsRemoved").value(0));

        assertThat(count("select count(*) from detected_patterns")).isEqualTo(rowsBefore).isPositive();
        assertThat(count("select coalesce(sum(version), 0) from detected_patterns")).isEqualTo(versionsBefore);
    }

    @Test
    void detectionIsForAdministratorsOnly() throws Exception {
        authorized(post("/api/v1/admin/patterns/detect"), userToken).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/patterns/detect")).andExpect(status().isUnauthorized());
    }

    /**
     * A corrected price can create a pattern and remove one. Both must show in
     * the stored rows, and nothing before the corrected day may be touched.
     */
    @Test
    void aCorrectedPriceAddsAndRemovesPatternsFromThatDayOnOnly() {
        // The most recent day that is not a doji and has a range to be one in.
        LocalDate corrected = jdbcTemplate.queryForObject("""
                select max(p.trade_date) from stock_prices p
                where p.stock_id = ? and p.high_price > p.low_price and p.close_price <> p.open_price
                  and not exists (select 1 from detected_patterns d
                                  where d.stock_id = p.stock_id and d.detected_date = p.trade_date
                                    and d.pattern = 'DOJI')
                """, LocalDate.class, infyId);
        List<Long> idsBefore = idsBefore(corrected);
        int versionsBefore = versionsBefore(corrected);
        // Close moved onto the open: still a valid candle, now with no body at all.
        jdbcTemplate.update("update stock_prices set close_price = open_price where stock_id = ? and trade_date = ?",
                infyId, corrected);
        try {
            var result = detectionService.detect(stockService.getStock(Exchange.NSE, "INFY"));

            assertThat(result.inserted()).isPositive();
            assertThat(dojiOn(corrected)).isEqualTo(1);
            assertThat(idsBefore(corrected)).isEqualTo(idsBefore);
            assertThat(versionsBefore(corrected)).isEqualTo(versionsBefore);
        } finally {
            // The provider's candle wins again, and the sync's follow-up restores the patterns.
            MarketDataSyncRun restore = syncService.start(SyncTrigger.MANUAL, "test", corrected, null);
            syncService.execute(restore.getId());
        }
        assertThat(dojiOn(corrected)).isZero();
        assertThat(storedFor(infyId)).hasSameSizeAs(CandlestickPatternDetector.detect(candles(infyId)));
    }

    @Test
    void stockEndpointReturnsThePatternsOfARangeOldestFirst() throws Exception {
        List<PatternMatch> expected = CandlestickPatternDetector.detect(candles(infyId));
        // A range that ends on the day of the middle occurrence, to show that the range is applied.
        LocalDate to = expected.get(expected.size() / 2).endDate();
        List<PatternMatch> inRange = expected.stream().filter(match -> !match.endDate().isAfter(to)).toList();

        String body = authorized(get("/api/v1/stocks/infy/patterns")
                .param("from", firstDay.toString()).param("to", to.toString()), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("INFY"))
                .andExpect(jsonPath("$.data.exchange").value("NSE"))
                .andExpect(jsonPath("$.data.timeframe").value("DAILY"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.from").value(firstDay.toString()))
                .andExpect(jsonPath("$.data.to").value(to.toString()))
                .andExpect(jsonPath("$.data.patterns.length()").value(inRange.size()))
                .andReturn().getResponse().getContentAsString();

        List<String> dates = JsonPath.read(body, "$.data.patterns[*].detectedDate");
        assertThat(dates).isSorted();
        assertThat(inRange.size()).isLessThan(expected.size());

        PatternMatch first = inRange.stream()
                .filter(match -> match.endDate().toString().equals(dates.get(0))
                        && match.pattern().name().equals(JsonPath.read(body, "$.data.patterns[0].pattern")))
                .findFirst().orElseThrow();
        assertThat(JsonPath.<String>read(body, "$.data.patterns[0].name")).isEqualTo(first.pattern().displayName());
        assertThat(JsonPath.<String>read(body, "$.data.patterns[0].direction"))
                .isEqualTo(first.pattern().direction().name());
        assertThat(JsonPath.<Integer>read(body, "$.data.patterns[0].candles")).isEqualTo(first.pattern().candles());
        assertThat(JsonPath.<String>read(body, "$.data.patterns[0].startDate")).isEqualTo(first.startDate().toString());
        assertThat(JsonPath.<String>read(body, "$.data.patterns[0].explanation")).isEqualTo(first.explanation());
    }

    @Test
    void scanListsPatternsOfAllStocksNewestFirstInPages() throws Exception {
        int total = count("select count(*) from detected_patterns");

        String body = authorized(get("/api/v1/patterns")
                .param("from", firstDay.toString()).param("to", lastDay.toString())
                .param("size", "10"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exchange").value("NSE"))
                .andExpect(jsonPath("$.data.from").value(firstDay.toString()))
                .andExpect(jsonPath("$.data.to").value(lastDay.toString()))
                .andExpect(jsonPath("$.data.detections.length()").value(10))
                .andExpect(jsonPath("$.data.detections[0].symbol").isString())
                .andExpect(jsonPath("$.data.detections[0].stockName").isString())
                .andExpect(jsonPath("$.data.detections[0].sampleData").value(true))
                .andExpect(jsonPath("$.data.detections[0].detection.explanation").isString())
                .andExpect(jsonPath("$.meta.page").value(0))
                .andExpect(jsonPath("$.meta.size").value(10))
                .andExpect(jsonPath("$.meta.totalElements").value(total))
                .andReturn().getResponse().getContentAsString();

        List<String> dates = JsonPath.read(body, "$.data.detections[*].detection.detectedDate");
        assertThat(dates).isSortedAccordingTo((a, b) -> b.compareTo(a));

        // The last page holds the remainder, and its rows are older than the first page's.
        int lastPage = (total - 1) / 10;
        String lastBody = authorized(get("/api/v1/patterns")
                .param("from", firstDay.toString()).param("to", lastDay.toString())
                .param("size", "10").param("page", String.valueOf(lastPage)), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.detections.length()").value(total - lastPage * 10))
                .andReturn().getResponse().getContentAsString();
        List<String> lastDates = JsonPath.read(lastBody, "$.data.detections[*].detection.detectedDate");
        assertThat(lastDates.get(0)).isLessThanOrEqualTo(dates.get(dates.size() - 1));
    }

    @Test
    void scanCanBeLimitedToOnePatternAndToARange() throws Exception {
        String busiest = jdbcTemplate.queryForObject("select pattern from detected_patterns group by pattern "
                + "order by count(*) desc, pattern limit 1", String.class);
        Integer ofThatKind = jdbcTemplate.queryForObject(
                "select count(*) from detected_patterns where pattern = ?", Integer.class, busiest);
        Integer onLastDay = jdbcTemplate.queryForObject(
                "select count(*) from detected_patterns where detected_date = ?", Integer.class, lastDay);

        String body = authorized(get("/api/v1/patterns").param("pattern", busiest)
                .param("from", firstDay.toString()).param("to", lastDay.toString()).param("size", "100"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(ofThatKind))
                .andReturn().getResponse().getContentAsString();
        List<String> patterns = JsonPath.read(body, "$.data.detections[*].detection.pattern");
        assertThat(patterns).isNotEmpty().containsOnly(busiest);

        authorized(get("/api/v1/patterns").param("from", lastDay.toString()).param("to", lastDay.toString()),
                userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(onLastDay));
    }

    @Test
    void scanWithoutDatesCoversTheWeekEndingToday() throws Exception {
        String body = authorized(get("/api/v1/patterns"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.size").value(25))
                .andReturn().getResponse().getContentAsString();

        LocalDate from = LocalDate.parse(JsonPath.read(body, "$.data.from"));
        LocalDate to = LocalDate.parse(JsonPath.read(body, "$.data.to"));
        assertThat(from).isEqualTo(to.minusDays(6));
        assertThat(to).isAfterOrEqualTo(lastDay);
    }

    @Test
    void scanLeavesOutStocksThatAreNoLongerActive() throws Exception {
        int total = count("select count(*) from detected_patterns");
        Integer ofInfy = jdbcTemplate.queryForObject(
                "select count(*) from detected_patterns where stock_id = ?", Integer.class, infyId);
        jdbcTemplate.update("update stocks set active = false where id = ?", infyId);
        try {
            authorized(get("/api/v1/patterns")
                    .param("from", firstDay.toString()).param("to", lastDay.toString()), userToken)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.meta.totalElements").value(total - ofInfy));
        } finally {
            jdbcTemplate.update("update stocks set active = true where id = ?", infyId);
        }
    }

    @Test
    void catalogueDescribesEveryPatternAndTheTrendRule() throws Exception {
        String body = authorized(get("/api/v1/patterns/catalogue"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trendLookbackDays").value(5))
                .andExpect(jsonPath("$.data.trendMinChangePercent").value(2))
                .andExpect(jsonPath("$.data.patterns.length()").value(CandlestickPattern.values().length))
                .andReturn().getResponse().getContentAsString();

        List<String> codes = JsonPath.read(body, "$.data.patterns[*].pattern");
        assertThat(codes).containsExactly("BULLISH_ENGULFING", "BEARISH_ENGULFING", "DOJI", "HAMMER",
                "SHOOTING_STAR", "MORNING_STAR", "EVENING_STAR");
        List<String> definitions = JsonPath.read(body, "$.data.patterns[*].definition");
        assertThat(definitions).allSatisfy(definition -> assertThat(definition).isNotBlank());
    }

    @Test
    void patternEndpointsFollowTheUsualRules() throws Exception {
        mockMvc.perform(get("/api/v1/patterns")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/patterns/catalogue")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/stocks/INFY/patterns")).andExpect(status().isUnauthorized());
        authorized(get("/api/v1/stocks/NOSUCH/patterns"), userToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        authorized(get("/api/v1/patterns").param("from", "2026-03-10").param("to", "2026-03-01"), userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(get("/api/v1/patterns").param("from", "2025-01-01").param("to", "2026-03-01"), userToken)
                .andExpect(status().isBadRequest());
        authorized(get("/api/v1/patterns").param("pattern", "HEAD_AND_SHOULDERS"), userToken)
                .andExpect(status().isBadRequest());
        authorized(get("/api/v1/patterns").param("size", "500"), userToken).andExpect(status().isBadRequest());
    }

    // --- helpers -------------------------------------------------------------------------------

    private List<Candle> candles(Long stockId) {
        return priceRepository.findByStockIdAndTimeframeOrderByTradeDate(stockId, Timeframe.DAILY).stream()
                .map(StockPrice::toCandle).toList();
    }

    private List<DetectedPattern> storedFor(Long stockId) {
        return patternRepository.findByStockIdAndTimeframeAndDetectedDateBetweenOrderByDetectedDateAscPatternAsc(
                stockId, Timeframe.DAILY, FAR_PAST, FAR_FUTURE);
    }

    /** Ids of the patterns that began before a day: unchanged when none was added or removed. */
    private List<Long> idsBefore(LocalDate day) {
        return jdbcTemplate.queryForList("select id from detected_patterns where stock_id = ? and detected_date < ? "
                + "order by id", Long.class, infyId, day);
    }

    private int versionsBefore(LocalDate day) {
        Integer sum = jdbcTemplate.queryForObject("select coalesce(sum(version), 0) from detected_patterns "
                + "where stock_id = ? and detected_date < ?", Integer.class, infyId, day);
        return sum == null ? 0 : sum;
    }

    private int dojiOn(LocalDate day) {
        Integer rows = jdbcTemplate.queryForObject("select count(*) from detected_patterns where stock_id = ? "
                + "and detected_date = ? and pattern = 'DOJI'", Integer.class, infyId, day);
        return rows == null ? 0 : rows;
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
        String email = "pat-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Pattern Tester", roles);
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
