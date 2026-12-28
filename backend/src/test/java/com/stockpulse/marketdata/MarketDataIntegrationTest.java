package com.stockpulse.marketdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.marketdata.service.TradingCalendarService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.time.DayOfWeek;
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

/** The sync and the stock endpoints, end to end against PostgreSQL with the mock provider. */
class MarketDataIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final int MOCK_STOCKS = 33;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private MarketDataSyncService syncService;
    @Autowired
    private MarketDataSyncRunRepository runRepository;
    @Autowired
    private TradingCalendarService calendar;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        userToken = signIn(List.of(RoleName.USER));
        adminToken = signIn(List.of(RoleName.USER, RoleName.ADMIN));
        awaitNoRunningSync();
        if (count("select count(*) from stock_prices") == 0) {
            assertThat(runSync(null, null).getStatus()).isEqualTo(SyncStatus.SUCCESS);
        }
    }

    // --- sync ----------------------------------------------------------------------------------

    @Test
    void syncLoadsStocksAndTheirHistoryUpToTheLastCompletedTradingDay() {
        LocalDate lastCompleted = calendar.lastCompletedTradingDay(Exchange.NSE);

        assertThat(count("select count(*) from stocks where active")).isEqualTo(MOCK_STOCKS);
        assertThat(count("select count(distinct stock_id) from stock_prices")).isEqualTo(MOCK_STOCKS);
        assertThat(jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class))
                .isEqualTo(lastCompleted);
        assertThat(count("select count(*) from stock_prices where data_source <> 'mock'")).isZero();
        assertThat(count("select count(*) from stock_prices where extract(isodow from trade_date) > 5")).isZero();
    }

    @Test
    void repeatingASyncChangesNothing() {
        int rowsBefore = count("select count(*) from stock_prices");
        int versionsBefore = count("select coalesce(sum(version), 0) from stock_prices");

        MarketDataSyncRun continued = runSync(null, null);
        MarketDataSyncRun sameRangeAgain = runSync(LocalDate.now().minusDays(30), null);

        for (MarketDataSyncRun run : List.of(continued, sameRangeAgain)) {
            assertThat(run.getStatus()).isEqualTo(SyncStatus.SUCCESS);
            assertThat(run.getStocksSucceeded()).isEqualTo(MOCK_STOCKS);
            assertThat(run.getRowsInserted()).isZero();
            assertThat(run.getRowsUpdated()).isZero();
            assertThat(run.getRowsMissing()).isZero();
        }
        assertThat(count("select count(*) from stock_prices")).isEqualTo(rowsBefore);
        assertThat(count("select coalesce(sum(version), 0) from stock_prices")).isEqualTo(versionsBefore);
    }

    @Test
    void syncRestoresDeletedRowsAndCorrectsChangedOnes() {
        Long stockId = jdbcTemplate.queryForObject("select id from stocks where symbol = 'INFY'", Long.class);
        List<LocalDate> lastDays = jdbcTemplate.queryForList(
                "select trade_date from stock_prices where stock_id = ? order by trade_date desc limit 3",
                LocalDate.class, stockId);
        jdbcTemplate.update("delete from stock_prices where stock_id = ? and trade_date = ?", stockId, lastDays.get(0));
        jdbcTemplate.update("update stock_prices set close_price = low_price where stock_id = ? and trade_date = ? "
                + "and close_price <> low_price", stockId, lastDays.get(1));
        int changed = count("select count(*) from stock_prices where stock_id = " + stockId
                + " and trade_date = '" + lastDays.get(1) + "' and close_price = low_price");

        MarketDataSyncRun run = runSync(lastDays.get(2), null);

        assertThat(run.getRowsInserted()).isEqualTo(1);
        assertThat(run.getRowsUpdated()).isEqualTo(changed);
        assertThat(run.getStatus()).isEqualTo(SyncStatus.SUCCESS);
    }

    @Test
    void aHolidayIsNeitherLoadedNorReportedAsMissing() throws Exception {
        // A weekday far enough back to be inside any history, with its candles removed first.
        LocalDate holiday = previousWeekday(LocalDate.now().minusDays(20));
        jdbcTemplate.update("delete from stock_prices where trade_date = ?", holiday);
        authorized(put("/api/v1/admin/trading-calendar/" + holiday).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradingDay\":false,\"description\":\"Test holiday\"}"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradingDay").value(false));
        try {
            MarketDataSyncRun run = runSync(holiday.minusDays(3), holiday.plusDays(3));

            assertThat(run.getRowsInserted()).isZero();
            assertThat(run.getRowsMissing()).isZero();
            assertThat(count("select count(*) from stock_prices where trade_date = '" + holiday + "'")).isZero();
        } finally {
            authorized(delete("/api/v1/admin/trading-calendar/" + holiday), adminToken).andExpect(status().isOk());
            runSync(holiday, holiday);
        }
        assertThat(count("select count(*) from stock_prices where trade_date = '" + holiday + "'"))
                .isEqualTo(MOCK_STOCKS);
    }

    @Test
    void administratorStartsASyncInTheBackgroundAndFollowsIt() throws Exception {
        String body = authorized(post("/api/v1/admin/market-data/sync"), adminToken)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("RUNNING"))
                .andExpect(jsonPath("$.data.trigger").value("MANUAL"))
                .andExpect(jsonPath("$.data.provider").value("mock"))
                .andReturn().getResponse().getContentAsString();
        Integer runId = JsonPath.read(body, "$.data.id");

        awaitNoRunningSync();

        authorized(get("/api/v1/admin/market-data/sync-runs/" + runId), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.stocksTotal").value(MOCK_STOCKS))
                .andExpect(jsonPath("$.data.finishedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.triggeredBy").value(org.hamcrest.Matchers.startsWith("user:")));
        authorized(get("/api/v1/admin/market-data/sync-runs").param("size", "1"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(runId))
                .andExpect(jsonPath("$.meta.totalElements").value(greaterThan(0)));
    }

    @Test
    void aSecondSyncIsRefusedWhileOneIsRunning() throws Exception {
        MarketDataSyncRun running = syncService.start(SyncTrigger.MANUAL, "test", null, null);
        try {
            authorized(post("/api/v1/admin/market-data/sync"), adminToken)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("CONFLICT"));
        } finally {
            syncService.closeInterruptedRuns();
        }
        assertThat(runRepository.findById(running.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.FAILED);
    }

    @Test
    void syncRangeIsValidated() throws Exception {
        authorized(post("/api/v1/admin/market-data/sync").contentType(MediaType.APPLICATION_JSON)
                .content("{\"to\":\"%s\"}".formatted(LocalDate.now().plusDays(10))), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(post("/api/v1/admin/market-data/sync").contentType(MediaType.APPLICATION_JSON)
                .content("{\"from\":\"2026-03-10\",\"to\":\"2026-03-01\"}"), adminToken)
                .andExpect(status().isBadRequest());
        assertThat(runRepository.findByStatus(SyncStatus.RUNNING)).isEmpty();
    }

    @Test
    void marketDataAdministrationIsForAdministratorsOnly() throws Exception {
        authorized(post("/api/v1/admin/market-data/sync"), userToken).andExpect(status().isForbidden());
        authorized(get("/api/v1/admin/market-data/sync-runs"), userToken).andExpect(status().isForbidden());
        authorized(get("/api/v1/admin/trading-calendar").param("year", "2026"), userToken)
                .andExpect(status().isForbidden());
        authorized(get("/api/v1/admin/market-data/provider"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("mock"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.intraday").value(false));
    }

    // --- stocks --------------------------------------------------------------------------------

    @Test
    void stocksNeedSignIn() throws Exception {
        mockMvc.perform(get("/api/v1/stocks")).andExpect(status().isUnauthorized());
    }

    @Test
    void stockListIsPagedSortedBySymbolAndCarriesQuotes() throws Exception {
        authorized(get("/api/v1/stocks").param("size", "5"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[0].symbol").value("ADANIPORTS"))
                .andExpect(jsonPath("$.data[1].symbol").value("ASIANPAINT"))
                .andExpect(jsonPath("$.data[0].exchange").value("NSE"))
                .andExpect(jsonPath("$.data[0].quote.close").value(greaterThan(0.0)))
                .andExpect(jsonPath("$.data[0].quote.previousClose").value(greaterThan(0.0)))
                .andExpect(jsonPath("$.data[0].quote.changePercent").isNumber())
                .andExpect(jsonPath("$.data[*].quote.sampleData", everyItem(is(true))))
                .andExpect(jsonPath("$.meta.totalElements").value(MOCK_STOCKS))
                .andExpect(jsonPath("$.meta.totalPages").value(7));
    }

    @Test
    void stockSearchMatchesSymbolOrNameAndFiltersBySector() throws Exception {
        authorized(get("/api/v1/stocks").param("q", "infy"), userToken)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].name").value("Infosys Ltd"));
        authorized(get("/api/v1/stocks").param("q", "mahindra"), userToken)
                .andExpect(jsonPath("$.data[*].symbol", hasItem("M&M")))
                .andExpect(jsonPath("$.data[*].symbol", hasItem("TECHM")))
                .andExpect(jsonPath("$.data[*].symbol", hasItem("KOTAKBANK")))
                .andExpect(jsonPath("$.data", hasSize(3)));
        authorized(get("/api/v1/stocks").param("sector", "Banking"), userToken)
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[*].sector", everyItem(is("Banking"))));
        authorized(get("/api/v1/stocks").param("q", "bank").param("sector", "Metals"), userToken)
                .andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.meta.totalElements").value(0));
        authorized(get("/api/v1/stocks").param("q", "%"), userToken)
                .andExpect(jsonPath("$.data", hasSize(0)));
        authorized(get("/api/v1/stocks/sectors"), userToken)
                .andExpect(jsonPath("$.data", hasItem("Banking")))
                .andExpect(jsonPath("$.data", hasSize(10)));
    }

    @Test
    void stockDetailWorksForSymbolsWithSpecialCharactersInAnyCase() throws Exception {
        authorized(get("/api/v1/stocks/{symbol}", "m&m"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("M&M"))
                .andExpect(jsonPath("$.data.name").value("Mahindra & Mahindra Ltd"))
                .andExpect(jsonPath("$.data.series").value("EQ"))
                .andExpect(jsonPath("$.data.quote.dataSource").value("mock"))
                .andExpect(jsonPath("$.data.quote.fetchedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.high52Week").value(greaterThan(0.0)))
                .andExpect(jsonPath("$.data.historyFrom").isNotEmpty());
        authorized(get("/api/v1/stocks/{symbol}", "BAJAJ-AUTO"), userToken).andExpect(status().isOk());
    }

    @Test
    void stockDetailFiguresAgreeWithTheStoredCandles() throws Exception {
        String body = authorized(get("/api/v1/stocks/TCS"), userToken).andReturn().getResponse().getContentAsString();
        double close = ((Number) JsonPath.read(body, "$.data.quote.close")).doubleValue();
        double previous = ((Number) JsonPath.read(body, "$.data.quote.previousClose")).doubleValue();
        double change = ((Number) JsonPath.read(body, "$.data.quote.change")).doubleValue();
        double high52 = ((Number) JsonPath.read(body, "$.data.high52Week")).doubleValue();
        double low52 = ((Number) JsonPath.read(body, "$.data.low52Week")).doubleValue();

        List<Double> lastTwo = jdbcTemplate.queryForList("select close_price from stock_prices p join stocks s "
                + "on s.id = p.stock_id where s.symbol = 'TCS' order by trade_date desc limit 2", Double.class);
        assertThat(close).isEqualTo(lastTwo.get(0));
        assertThat(previous).isEqualTo(lastTwo.get(1));
        assertThat(change).isCloseTo(lastTwo.get(0) - lastTwo.get(1), org.assertj.core.data.Offset.offset(0.0001));
        assertThat(high52).isGreaterThanOrEqualTo(close);
        assertThat(low52).isLessThanOrEqualTo(close);
    }

    @Test
    void unknownStockIs404() throws Exception {
        authorized(get("/api/v1/stocks/NOSUCH"), userToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        authorized(get("/api/v1/stocks/NOSUCH/prices"), userToken).andExpect(status().isNotFound());
    }

    @Test
    void priceHistoryReturnsTheRequestedRangeOldestFirst() throws Exception {
        LocalDate to = calendar.lastCompletedTradingDay(Exchange.NSE);
        LocalDate from = to.minusDays(13);

        String body = authorized(get("/api/v1/stocks/INFY/prices")
                .param("from", from.toString()).param("to", to.toString()), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("INFY"))
                .andExpect(jsonPath("$.data.timeframe").value("DAILY"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.candles[0].open").isNumber())
                .andExpect(jsonPath("$.data.candles[0].volume").isNumber())
                .andReturn().getResponse().getContentAsString();

        List<String> dates = JsonPath.read(body, "$.data.candles[*].date");
        assertThat(dates).hasSize(10).isSorted();
        assertThat(dates.get(dates.size() - 1)).isEqualTo(to.toString());
        assertThat(LocalDate.parse(dates.get(0))).isAfterOrEqualTo(from);
    }

    @Test
    void priceHistoryDefaultsToTheLastYearOfWhatIsStored() throws Exception {
        String body = authorized(get("/api/v1/stocks/INFY/prices"), userToken)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        List<String> dates = JsonPath.read(body, "$.data.candles[*].date");
        assertThat(dates).isNotEmpty().isSorted();
        assertThat(LocalDate.parse(JsonPath.read(body, "$.data.from"))).isEqualTo(
                LocalDate.parse(JsonPath.<String>read(body, "$.data.to")).minusYears(1));
    }

    @Test
    void priceHistoryRejectsBadRanges() throws Exception {
        authorized(get("/api/v1/stocks/INFY/prices").param("from", "2026-03-10").param("to", "2026-03-01"), userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(get("/api/v1/stocks/INFY/prices").param("from", "2010-01-01").param("to", "2026-03-01"), userToken)
                .andExpect(status().isBadRequest());
        authorized(get("/api/v1/stocks/INFY/prices").param("from", "yesterday"), userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("from"));
        authorized(get("/api/v1/stocks").param("exchange", "NYSE"), userToken)
                .andExpect(status().isBadRequest());
    }

    // --- trading calendar ----------------------------------------------------------------------

    @Test
    void calendarEntriesCanBeCreatedReplacedListedAndRemoved() throws Exception {
        String path = "/api/v1/admin/trading-calendar/2031-01-26";
        authorized(put(path).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradingDay\":false,\"description\":\" Republic Day \"}"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description").value("Republic Day"));
        authorized(put(path).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradingDay\":true,\"description\":\"Special session\"}"), adminToken)
                .andExpect(status().isOk());

        authorized(get("/api/v1/admin/trading-calendar").param("year", "2031"), adminToken)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].date").value("2031-01-26"))
                .andExpect(jsonPath("$.data[0].tradingDay").value(true))
                .andExpect(jsonPath("$.data[0].description").value("Special session"));
        // 26 January 2031 is a Sunday: the special session makes it a trading day.
        assertThat(calendar.tradingDays(Exchange.NSE, LocalDate.of(2031, 1, 25), LocalDate.of(2031, 1, 27)))
                .containsExactly(LocalDate.of(2031, 1, 26), LocalDate.of(2031, 1, 27));

        authorized(put(path).contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"\"}"), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(delete(path), adminToken).andExpect(status().isOk());
        authorized(delete(path), adminToken).andExpect(status().isNotFound());
        authorized(get("/api/v1/admin/trading-calendar").param("year", "2031"), adminToken)
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    // --- helpers -------------------------------------------------------------------------------

    private MarketDataSyncRun runSync(LocalDate from, LocalDate to) {
        MarketDataSyncRun run = syncService.start(SyncTrigger.MANUAL, "test", from, to);
        syncService.execute(run.getId());
        return runRepository.findById(run.getId()).orElseThrow();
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

    private static LocalDate previousWeekday(LocalDate date) {
        LocalDate day = date;
        while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            day = day.minusDays(1);
        }
        return day;
    }

    private String signIn(List<RoleName> roles) throws Exception {
        String email = "md-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Market Data Tester", roles);
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
