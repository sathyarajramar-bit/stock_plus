package com.stockpulse.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.analysis.entity.AnalysisTrigger;
import com.stockpulse.analysis.service.DailyAnalysisService;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The daily analysis end to end: run after a sync, stored without duplicates, read through the API. */
class DailyAnalysisIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final String TEST_STRATEGY_PREFIX = "Test strategy ";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private MarketDataSyncService syncService;
    @Autowired
    private MarketDataSyncRunRepository syncRunRepository;
    @Autowired
    private DailyAnalysisService analysisService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String userToken;
    private String adminToken;
    private LocalDate lastDay;
    private long syncRunId;

    @BeforeEach
    void setUp() throws Exception {
        userToken = signIn(List.of(RoleName.USER));
        adminToken = signIn(List.of(RoleName.USER, RoleName.ADMIN));
        awaitNoRunningSync();
        // A sync brings prices up to date and, through its finished event, runs everything that
        // follows: indicators, patterns, scores and then the analysis.
        MarketDataSyncRun run = syncService.start(SyncTrigger.SCHEDULED, "test", null, null);
        syncService.execute(run.getId());
        assertThat(syncRunRepository.findById(run.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.SUCCESS);
        syncRunId = run.getId();
        lastDay = jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class);
    }

    @AfterEach
    void removeTestStrategies() {
        jdbcTemplate.update("delete from trading_strategies where name like ?", TEST_STRATEGY_PREFIX + "%");
    }

    @Test
    void theDeliveredStrategiesCanAllBeRead() throws Exception {
        authorized(get("/api/v1/strategies"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].name").value("Highest scores"))
                .andExpect(jsonPath("$.data[0].minScore").value(60))
                .andExpect(jsonPath("$.data[0].conditions").doesNotExist())
                .andExpect(jsonPath("$.data[0].systemDefined").value(true))
                .andExpect(jsonPath("$.data[1].name").value("Trend with momentum"))
                .andExpect(jsonPath("$.data[1].conditions").value("All of: Close is above EMA (20); EMA (20) is "
                        + "above EMA (50); MACD line is above MACD signal line; RSI (14) is at or above 50; "
                        + "RSI (14) is at or below 70"))
                .andExpect(jsonPath("$.data[1].definition.children.length()").value(5))
                .andExpect(jsonPath("$.data[2].conditions").isString())
                .andExpect(jsonPath("$.data[3].conditions").isString());
    }

    @Test
    void aSyncIsFollowedByAnAnalysisOfEveryStockUnderEveryStrategy() {
        Map<String, Object> run = jdbcTemplate.queryForMap(
                "select * from analysis_runs where triggered_by = ?", "sync:" + syncRunId);

        assertThat(run.get("status")).isEqualTo("SUCCESS");
        assertThat(run.get("trigger_type")).isEqualTo("SCHEDULED");
        assertThat(run.get("trade_date").toString()).isEqualTo(lastDay.toString());
        assertThat(run.get("strategies_total")).isEqualTo(4);
        assertThat(run.get("strategies_succeeded")).isEqualTo(4);
        assertThat(run.get("stocks_analysed")).isEqualTo(33);
        assertThat(run.get("finished_at")).isNotNull();
        assertThat(count("select count(*) from stock_analysis where trade_date = '" + lastDay + "'"))
                .isEqualTo(4 * 33);
        // Scores were stored before the analysis read them.
        assertThat(count("select count(*) from stock_analysis a where a.trade_date = '" + lastDay + "' and "
                + "a.score is distinct from (select c.score from stock_scores c where c.stock_id = a.stock_id "
                + "and c.trade_date = a.trade_date)")).isZero();
    }

    @Test
    void theSameStockDayAndStrategyIsNeverStoredTwice() {
        int rowsBefore = count("select count(*) from stock_analysis");
        int versionsBefore = count("select coalesce(sum(version), 0) from stock_analysis");

        var again = analysisService.run(AnalysisTrigger.MANUAL, "test", null);

        assertThat(again.status().name()).isEqualTo("SUCCESS");
        assertThat(again.tradeDate()).isEqualTo(lastDay);
        assertThat(again.rowsInserted()).isZero();
        assertThat(again.rowsUpdated()).isZero();
        assertThat(again.rowsUnchanged()).isEqualTo(4 * 33);
        assertThat(count("select count(*) from stock_analysis")).isEqualTo(rowsBefore);
        assertThat(count("select coalesce(sum(version), 0) from stock_analysis")).isEqualTo(versionsBefore);
        assertThat(count("select count(*) from (select stock_id, strategy_id, trade_date from stock_analysis "
                + "group by 1, 2, 3 having count(*) > 1) d")).isZero();
    }

    @Test
    void theWatchlistOfTheScoreStrategyIsTheHighestScoresOfTheDay() throws Exception {
        long strategyId = strategyId("Highest scores");
        List<String> expected = jdbcTemplate.queryForList("""
                select s.symbol from stock_scores c join stocks s on s.id = c.stock_id
                where c.trade_date = ? and c.score >= 60 order by c.score desc, s.symbol limit 20
                """, String.class, lastDay);

        String body = authorized(get("/api/v1/research-watchlist").param("strategyId", String.valueOf(strategyId)),
                userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.strategy.name").value("Highest scores"))
                .andExpect(jsonPath("$.data.tradeDate").value(lastDay.toString()))
                .andExpect(jsonPath("$.data.stocksAnalysed").value(33))
                .andExpect(jsonPath("$.data.stocksMeetingConditions").value(33))
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(body, "$.data.entries[*].symbol")).isEqualTo(expected);
        if (!expected.isEmpty()) {
            assertThat(JsonPath.<Integer>read(body, "$.data.entries[0].rank")).isEqualTo(1);
            assertThat(JsonPath.<Boolean>read(body, "$.data.sampleData")).isTrue();
            assertThat(JsonPath.<String>read(body, "$.data.entries[0].classificationLabel")).isNotBlank();
            assertThat(JsonPath.<String>read(body, "$.data.entries[0].stockName")).isNotBlank();
        }
    }

    @Test
    void theWatchlistOfAConditionStrategyHoldsExactlyTheStocksThatMeetTheConditions() throws Exception {
        long strategyId = strategyId("Trend with momentum");
        // The same conditions, written independently in SQL.
        List<String> expected = jdbcTemplate.queryForList("""
                select s.symbol
                from stocks s
                join stock_prices p on p.stock_id = s.id and p.trade_date = ?
                join technical_indicators i on i.stock_id = s.id and i.trade_date = p.trade_date
                join stock_scores c on c.stock_id = s.id and c.trade_date = p.trade_date
                where p.close_price > i.ema_20 and i.ema_20 > i.ema_50 and i.macd > i.macd_signal
                  and i.rsi_14 >= 50 and i.rsi_14 <= 70 and c.score >= 55
                order by c.score desc, s.symbol limit 20
                """, String.class, lastDay);

        String body = authorized(get("/api/v1/research-watchlist").param("strategyId", String.valueOf(strategyId)),
                userToken).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<List<String>>read(body, "$.data.entries[*].symbol")).isEqualTo(expected);
        for (int i = 0; i < expected.size(); i++) {
            assertThat(JsonPath.<Integer>read(body, "$.data.entries[" + i + "].rank")).isEqualTo(i + 1);
            assertThat(JsonPath.<List<String>>read(body, "$.data.entries[" + i + "].reasons")).hasSize(5);
        }
    }

    @Test
    void aPastDayCanBeAnalysedAndReadWithoutTouchingOtherDays() throws Exception {
        LocalDate earlier = jdbcTemplate.queryForObject("select trade_date from (select distinct trade_date "
                + "from stock_prices order by trade_date desc limit 1 offset 5) d", LocalDate.class);
        long strategyId = strategyId("Highest scores");
        int lastDayVersions = count("select coalesce(sum(version), 0) from stock_analysis where trade_date = '"
                + lastDay + "'");

        authorized(post("/api/v1/admin/analysis/run").param("asOf", earlier.toString()), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.trigger").value("MANUAL"))
                .andExpect(jsonPath("$.data.tradeDate").value(earlier.toString()))
                .andExpect(jsonPath("$.data.stocksAnalysed").value(33));

        List<String> expected = jdbcTemplate.queryForList("""
                select s.symbol from stock_scores c join stocks s on s.id = c.stock_id
                where c.trade_date = ? and c.score >= 60 order by c.score desc, s.symbol limit 20
                """, String.class, earlier);
        String body = authorized(get("/api/v1/research-watchlist").param("strategyId", String.valueOf(strategyId))
                .param("asOf", earlier.toString()), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").value(earlier.toString()))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.data.entries[*].symbol")).isEqualTo(expected);
        assertThat(count("select coalesce(sum(version), 0) from stock_analysis where trade_date = '" + lastDay
                + "'")).isEqualTo(lastDayVersions);

        String days = authorized(get("/api/v1/research-watchlist/days")
                .param("strategyId", String.valueOf(strategyId)), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].tradeDate").value(lastDay.toString()))
                .andExpect(jsonPath("$.data[0].stocksAnalysed").value(33))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(days, "$.data[*].tradeDate")).contains(earlier.toString());
        assertThat(JsonPath.<Integer>read(days, "$.meta.totalElements")).isGreaterThanOrEqualTo(2);

        authorized(get("/api/v1/research-watchlist").param("strategyId", String.valueOf(strategyId))
                .param("asOf", "2000-01-01"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").doesNotExist())
                .andExpect(jsonPath("$.data.entries.length()").value(0));
    }

    @Test
    void aStockHasAnAnalysisHistory() throws Exception {
        authorized(get("/api/v1/stocks/infy/analysis").param("size", "4"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].tradeDate").value(lastDay.toString()))
                .andExpect(jsonPath("$.data[0].strategyName").value("Highest scores"))
                .andExpect(jsonPath("$.data[0].conditionsMet").value(true))
                .andExpect(jsonPath("$.data[0].score").isNumber())
                .andExpect(jsonPath("$.data[0].close").isNumber())
                .andExpect(jsonPath("$.data[0].reasons").isArray())
                .andExpect(jsonPath("$.data[3].strategyName").value("Oversold with a bullish pattern"))
                .andExpect(jsonPath("$.meta.totalElements").isNumber());
        authorized(get("/api/v1/stocks/NOSUCH/analysis"), userToken).andExpect(status().isNotFound());
    }

    @Test
    void anAdministratorMaintainsStrategies() throws Exception {
        String name = TEST_STRATEGY_PREFIX + UUID.randomUUID();
        String body = """
                {"name": "%s", "description": "RSI below 100", "maxStocks": 3,
                 "definition": {"type": "GROUP", "match": "ALL", "children": [
                     {"type": "COMPARE", "field": "RSI_14", "operator": "LESS_THAN", "value": 100}]}}
                """.formatted(name);

        String created = authorized(post("/api/v1/admin/strategies").contentType(MediaType.APPLICATION_JSON)
                .content(body), adminToken)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value(name))
                .andExpect(jsonPath("$.data.conditions").value("RSI (14) is below 100"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.systemDefined").value(false))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.data.id");

        authorized(post("/api/v1/admin/strategies").contentType(MediaType.APPLICATION_JSON).content(body),
                adminToken).andExpect(status().isConflict());

        // The next analysis includes it: every stock has an RSI below 100, the three best scores are listed.
        authorized(post("/api/v1/admin/analysis/run"), adminToken)
                .andExpect(jsonPath("$.data.strategiesTotal").value(5))
                .andExpect(jsonPath("$.data.rowsInserted").value(33))
                .andExpect(jsonPath("$.data.rowsUnchanged").value(4 * 33));
        List<String> expected = jdbcTemplate.queryForList("""
                select s.symbol from stock_scores c join stocks s on s.id = c.stock_id
                where c.trade_date = ? order by c.score desc, s.symbol limit 3
                """, String.class, lastDay);
        String watchlist = authorized(get("/api/v1/research-watchlist").param("strategyId", String.valueOf(id)),
                userToken).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(watchlist, "$.data.entries[*].symbol")).isEqualTo(expected);
        assertThat(JsonPath.<String>read(watchlist, "$.data.entries[0].reasons[0]")).startsWith("RSI (14) ");

        // Switched off: no longer listed for users, no longer analysed.
        authorized(put("/api/v1/admin/strategies/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("\"maxStocks\": 3", "\"maxStocks\": 3, \"active\": false")), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
        String active = authorized(get("/api/v1/strategies"), userToken).andReturn().getResponse()
                .getContentAsString();
        assertThat(JsonPath.<List<String>>read(active, "$.data[*].name")).doesNotContain(name);
        String all = authorized(get("/api/v1/admin/strategies"), adminToken).andReturn().getResponse()
                .getContentAsString();
        assertThat(JsonPath.<List<String>>read(all, "$.data[*].name")).contains(name);
        authorized(post("/api/v1/admin/analysis/run"), adminToken)
                .andExpect(jsonPath("$.data.strategiesTotal").value(4));

        authorized(delete("/api/v1/admin/strategies/" + id), adminToken).andExpect(status().isOk());
        assertThat(count("select count(*) from stock_analysis where strategy_id = " + id)).isZero();
        authorized(get("/api/v1/research-watchlist").param("strategyId", String.valueOf(id)), userToken)
                .andExpect(status().isNotFound());
    }

    @Test
    void strategiesThatBreakARuleAreRefused() throws Exception {
        String name = TEST_STRATEGY_PREFIX + UUID.randomUUID();
        authorized(post("/api/v1/admin/strategies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"maxStocks\": 5}".formatted(name)), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("A strategy needs conditions, a lowest score, or both."));
        authorized(post("/api/v1/admin/strategies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"minScore\": 60}".formatted(name)), adminToken)
                .andExpect(status().isBadRequest());
        authorized(post("/api/v1/admin/strategies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"%s\", \"minScore\": 60, \"maxStocks\": 500}".formatted(name)), adminToken)
                .andExpect(status().isBadRequest());
        authorized(post("/api/v1/admin/strategies").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "%s", "maxStocks": 5, "definition": {"type": "GROUP", "match": "ALL",
                         "children": [{"type": "COMPARE", "field": "RSI_14", "operator": "LESS_THAN", "value": 500}]}}
                        """.formatted(name)), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(delete("/api/v1/admin/strategies/" + strategyId("Highest scores")), adminToken)
                .andExpect(status().isConflict());
        authorized(delete("/api/v1/admin/strategies/999999"), adminToken).andExpect(status().isNotFound());
    }

    @Test
    void analysisRunsAreListedNewestFirst() throws Exception {
        authorized(get("/api/v1/admin/analysis/runs").param("size", "5"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].triggeredBy").value("sync:" + syncRunId))
                .andExpect(jsonPath("$.data[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].startedAt").isString())
                .andExpect(jsonPath("$.meta.totalElements").isNumber());
    }

    @Test
    void theAnalysisFollowsTheUsualRulesOfTheApi() throws Exception {
        mockMvc.perform(get("/api/v1/strategies")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/research-watchlist").param("strategyId", "1"))
                .andExpect(status().isUnauthorized());
        authorized(post("/api/v1/admin/analysis/run"), userToken).andExpect(status().isForbidden());
        authorized(get("/api/v1/admin/analysis/runs"), userToken).andExpect(status().isForbidden());
        authorized(get("/api/v1/admin/strategies"), userToken).andExpect(status().isForbidden());
        authorized(get("/api/v1/research-watchlist"), userToken).andExpect(status().isBadRequest());
        authorized(get("/api/v1/research-watchlist").param("strategyId", "999999"), userToken)
                .andExpect(status().isNotFound());
        authorized(get("/api/v1/research-watchlist/days").param("strategyId", "999999"), userToken)
                .andExpect(status().isNotFound());
    }

    // --- helpers -----------------------------------------------------------------------------------

    private long strategyId(String name) {
        Long id = jdbcTemplate.queryForObject("select id from trading_strategies where name = ?", Long.class, name);
        return id == null ? -1 : id;
    }

    private void awaitNoRunningSync() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (!syncRunRepository.findByStatus(SyncStatus.RUNNING).isEmpty()) {
            assertThat(Instant.now()).as("a sync is still running after 60 seconds").isBefore(deadline);
            Thread.sleep(100);
        }
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private String signIn(List<RoleName> roles) throws Exception {
        String email = "analysis-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Analysis Tester", roles);
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
