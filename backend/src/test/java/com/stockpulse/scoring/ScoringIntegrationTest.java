package com.stockpulse.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.marketdata.entity.MarketDataSyncRun;
import com.stockpulse.marketdata.entity.SyncStatus;
import com.stockpulse.marketdata.entity.SyncTrigger;
import com.stockpulse.marketdata.repository.MarketDataSyncRunRepository;
import com.stockpulse.marketdata.service.MarketDataSyncService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Scores end to end: calculated after a sync, stored in PostgreSQL, read and configured through the API. */
class ScoringIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final String DEFAULT_PROFILE = profileBody(15, 15, 20, 10, 10, 15, 15, 75, 60, 40);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private MarketDataSyncService syncService;
    @Autowired
    private MarketDataSyncRunRepository runRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String userToken;
    private String adminToken;
    private LocalDate lastDay;

    @BeforeEach
    void setUp() throws Exception {
        userToken = signIn(List.of(RoleName.USER));
        adminToken = signIn(List.of(RoleName.USER, RoleName.ADMIN));
        awaitNoRunningSync();
        // A sync brings prices and, through its finished event, indicators, patterns and then scores up to date.
        MarketDataSyncRun run = syncService.start(SyncTrigger.MANUAL, "test", null, null);
        syncService.execute(run.getId());
        assertThat(runRepository.findById(run.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.SUCCESS);
        lastDay = jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class);
    }

    @Test
    void aSyncScoresEveryStockOnTheLatestDay() {
        assertThat(count("select count(*) from stock_scores where trade_date = '" + lastDay + "'")).isEqualTo(33);
        assertThat(count("select count(*) from stock_scores where score < 0 or score > 100")).isZero();
        // The classification follows the thresholds of the default profile.
        assertThat(count("""
                select count(*) from stock_scores where classification <> case
                    when score >= 75 then 'STRONG_CANDIDATE' when score >= 60 then 'POTENTIAL_CANDIDATE'
                    when score >= 40 then 'NEUTRAL' else 'WEAK_CANDIDATE' end
                """)).isZero();
        assertThat(count("select count(distinct classification) from stock_scores")).isGreaterThanOrEqualTo(3);
    }

    @Test
    void aStoredScoreIsTheWeightedAverageOfItsStoredComponents() throws Exception {
        String body = authorized(get("/api/v1/scores").param("size", "100"), userToken)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> scores = JsonPath.read(body, "$.data.scores");

        assertThat(scores).hasSize(33);
        for (Map<String, Object> score : scores) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> components = (List<Map<String, Object>>) score.get("components");
            long weighted = 0;
            int rated = 0;
            int total = 0;
            for (Map<String, Object> component : components) {
                int weight = (Integer) component.get("weight");
                total += weight;
                assertThat((String) component.get("explanation")).isNotBlank();
                if (component.get("points") != null) {
                    weighted += (long) (Integer) component.get("points") * weight;
                    rated += weight;
                } else {
                    assertThat((String) component.get("explanation")).startsWith("Not rated: ");
                }
            }
            assertThat(total).isEqualTo(100);
            assertThat(new BigDecimal(score.get("score").toString())).as((String) score.get("symbol"))
                    .isEqualByComparingTo(BigDecimal.valueOf(weighted)
                            .divide(BigDecimal.valueOf(rated), 2, RoundingMode.HALF_UP));
            assertThat(score.get("coveragePercent")).isEqualTo(rated * 100 / total);
        }
    }

    @Test
    void daysOnWhichTooLittleCanBeRatedHaveNoScore() {
        // On a stock's first stored day there is no indicator and no previous close.
        assertThat(count("""
                select count(*) from stock_scores c
                where c.trade_date = (select min(p.trade_date) from stock_prices p where p.stock_id = c.stock_id)
                """)).isZero();
        assertThat(count("select count(*) from stock_scores where coverage_percent < 50")).isZero();
    }

    @Test
    void scoringAgainChangesNothing() throws Exception {
        int rowsBefore = count("select count(*) from stock_scores");
        int versionsBefore = count("select coalesce(sum(version), 0) from stock_scores");

        authorized(post("/api/v1/admin/scoring/recalculate"), adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocksTotal").value(33))
                .andExpect(jsonPath("$.data.stocksSucceeded").value(33))
                .andExpect(jsonPath("$.data.stocksFailed").value(0))
                .andExpect(jsonPath("$.data.rowsInserted").value(0))
                .andExpect(jsonPath("$.data.rowsUpdated").value(0))
                .andExpect(jsonPath("$.data.rowsDeleted").value(0));

        assertThat(count("select count(*) from stock_scores")).isEqualTo(rowsBefore).isPositive();
        assertThat(count("select coalesce(sum(version), 0) from stock_scores")).isEqualTo(versionsBefore);
    }

    @Test
    void theRankingListsTheLatestDayHighestFirstInPages() throws Exception {
        String body = authorized(get("/api/v1/scores").param("size", "10"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exchange").value("NSE"))
                .andExpect(jsonPath("$.data.tradeDate").value(lastDay.toString()))
                .andExpect(jsonPath("$.data.scores.length()").value(10))
                .andExpect(jsonPath("$.data.scores[0].stockName").isString())
                .andExpect(jsonPath("$.data.scores[0].sampleData").value(true))
                .andExpect(jsonPath("$.data.scores[0].classificationLabel").isString())
                .andExpect(jsonPath("$.data.scores[0].components.length()").value(7))
                .andExpect(jsonPath("$.meta.totalElements").value(33))
                .andReturn().getResponse().getContentAsString();

        List<Number> scores = JsonPath.read(body, "$.data.scores[*].score");
        assertThat(scores.stream().map(Number::doubleValue).toList()).isSortedAccordingTo(Comparator.reverseOrder());
        String best = jdbcTemplate.queryForObject("select s.symbol from stock_scores c join stocks s "
                + "on s.id = c.stock_id where c.trade_date = ? order by c.score desc, s.symbol limit 1",
                String.class, lastDay);
        assertThat(JsonPath.<String>read(body, "$.data.scores[0].symbol")).isEqualTo(best);

        for (String classification : List.of("STRONG_CANDIDATE", "POTENTIAL_CANDIDATE", "NEUTRAL",
                "WEAK_CANDIDATE")) {
            int expected = count("select count(*) from stock_scores where trade_date = '" + lastDay
                    + "' and classification = '" + classification + "'");
            assertThat(JsonPath.<Integer>read(body, "$.data.stocksByClassification." + classification))
                    .isEqualTo(expected);
            String filtered = authorized(get("/api/v1/scores").param("classification", classification)
                    .param("size", "100"), userToken)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.meta.totalElements").value(expected))
                    .andReturn().getResponse().getContentAsString();
            List<String> found = JsonPath.read(filtered, "$.data.scores[*].classification");
            assertThat(found).hasSize(expected).allMatch(classification::equals);
        }
    }

    @Test
    void theRankingOfAPastDayUsesTheScoresOfThatDay() throws Exception {
        LocalDate earlier = jdbcTemplate.queryForObject("select trade_date from (select distinct trade_date "
                + "from stock_scores order by trade_date desc limit 1 offset 10) d", LocalDate.class);
        String best = jdbcTemplate.queryForObject("select s.symbol from stock_scores c join stocks s "
                + "on s.id = c.stock_id where c.trade_date = ? order by c.score desc, s.symbol limit 1",
                String.class, earlier);

        authorized(get("/api/v1/scores").param("asOf", earlier.toString()), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").value(earlier.toString()))
                .andExpect(jsonPath("$.data.scores[0].symbol").value(best));
        authorized(get("/api/v1/scores").param("asOf", "2000-01-01"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").doesNotExist())
                .andExpect(jsonPath("$.data.scores.length()").value(0))
                .andExpect(jsonPath("$.data.stocksByClassification.NEUTRAL").value(0))
                .andExpect(jsonPath("$.meta.totalElements").value(0));
    }

    @Test
    void aStockHasALatestScoreAndAHistory() throws Exception {
        BigDecimal stored = jdbcTemplate.queryForObject("select c.score from stock_scores c join stocks s "
                + "on s.id = c.stock_id where s.symbol = 'INFY' and c.trade_date = ?", BigDecimal.class, lastDay);
        int days = count("select count(*) from stock_scores c join stocks s on s.id = c.stock_id "
                + "where s.symbol = 'INFY'");

        authorized(get("/api/v1/stocks/infy/score"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("INFY"))
                .andExpect(jsonPath("$.data.tradeDate").value(lastDay.toString()))
                .andExpect(jsonPath("$.data.score").value(stored.doubleValue()))
                .andExpect(jsonPath("$.data.classification").isString())
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.components.length()").value(7))
                .andExpect(jsonPath("$.data.components[0].component").value("RSI"))
                .andExpect(jsonPath("$.data.components[0].label").value("RSI"))
                .andExpect(jsonPath("$.data.components[0].weight").value(15));
        authorized(get("/api/v1/stocks/INFY/score").param("asOf", "2000-01-01"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.symbol").value("INFY"))
                .andExpect(jsonPath("$.data.score").doesNotExist())
                .andExpect(jsonPath("$.data.components.length()").value(0));

        String history = authorized(get("/api/v1/stocks/INFY/scores"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scores.length()").value(days))
                .andReturn().getResponse().getContentAsString();
        List<String> dates = JsonPath.read(history, "$.data.scores[*].date");
        assertThat(dates).isSorted().last().isEqualTo(lastDay.toString());
        authorized(get("/api/v1/stocks/INFY/scores").param("from", lastDay.toString())
                .param("to", lastDay.toString()), userToken)
                .andExpect(jsonPath("$.data.scores.length()").value(1))
                .andExpect(jsonPath("$.data.scores[0].score").value(stored.doubleValue()));
    }

    @Test
    void theMethodologyStatesWeightsRulesAndClassifications() throws Exception {
        authorized(get("/api/v1/scores/methodology"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Default"))
                .andExpect(jsonPath("$.data.components.length()").value(7))
                .andExpect(jsonPath("$.data.components[2].component").value("EMA_TREND"))
                .andExpect(jsonPath("$.data.components[2].weight").value(20))
                .andExpect(jsonPath("$.data.components[2].rule").isString())
                .andExpect(jsonPath("$.data.classifications.length()").value(4))
                .andExpect(jsonPath("$.data.classifications[0].classification").value("STRONG_CANDIDATE"))
                .andExpect(jsonPath("$.data.classifications[0].label").value("Strong Candidate"))
                .andExpect(jsonPath("$.data.classifications[0].minScore").value(75))
                .andExpect(jsonPath("$.data.classifications[3].minScore").value(0))
                .andExpect(jsonPath("$.data.minCoveragePercent").value(50));
    }

    @Test
    void changingTheProfileRescoresEverything() throws Exception {
        int rsiPoints = jdbcTemplate.queryForObject("""
                select (elem ->> 'points')::int from stock_scores c join stocks s on s.id = c.stock_id,
                       jsonb_array_elements(c.components::jsonb) elem
                where s.symbol = 'INFY' and c.trade_date = ? and elem ->> 'component' = 'RSI'
                """, Integer.class, lastDay);
        try {
            // Only the RSI counts, and "strong" starts at 90.
            authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                    .content(profileBody(10, 0, 0, 0, 0, 0, 0, 90, 50, 30)), adminToken)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.profile.components[0].weight").value(10))
                    .andExpect(jsonPath("$.data.profile.components[1].weight").value(0))
                    .andExpect(jsonPath("$.data.profile.classifications[0].minScore").value(90))
                    .andExpect(jsonPath("$.data.recalculation.stocksSucceeded").value(33))
                    .andExpect(jsonPath("$.data.recalculation.rowsUpdated").isNumber());

            authorized(get("/api/v1/stocks/INFY/score"), userToken)
                    .andExpect(jsonPath("$.data.score").value((double) rsiPoints))
                    .andExpect(jsonPath("$.data.coveragePercent").value(100))
                    .andExpect(jsonPath("$.data.components.length()").value(1))
                    .andExpect(jsonPath("$.data.classification").value(rsiPoints >= 90 ? "STRONG_CANDIDATE"
                            : rsiPoints >= 50 ? "POTENTIAL_CANDIDATE" : rsiPoints >= 30 ? "NEUTRAL"
                            : "WEAK_CANDIDATE"));
            authorized(get("/api/v1/scores/methodology"), userToken)
                    .andExpect(jsonPath("$.data.classifications[1].minScore").value(50));
            assertThat(jdbcTemplate.queryForObject("select updated_by from scoring_profiles where name = 'Default'",
                    String.class)).startsWith("user:");
        } finally {
            authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                    .content(DEFAULT_PROFILE), adminToken).andExpect(status().isOk());
        }
        authorized(get("/api/v1/stocks/INFY/score"), userToken)
                .andExpect(jsonPath("$.data.components.length()").value(7));
    }

    @Test
    void aProfileThatBreaksARuleIsRefusedAndNothingChanges() throws Exception {
        int versionsBefore = count("select coalesce(sum(version), 0) from stock_scores");

        authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                .content(profileBody(0, 0, 0, 0, 0, 0, 0, 75, 60, 40)), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("At least one component needs a weight above 0."));
        authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                .content(profileBody(15, 15, 20, 10, 10, 15, 15, 60, 75, 40)), adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("The thresholds must rise from neutral to potential "
                        + "to strong, between 1 and 100."));
        authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                .content(profileBody(150, 15, 20, 10, 10, 15, 15, 75, 60, 40)), adminToken)
                .andExpect(status().isBadRequest());
        authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                .content("{\"weights\": {\"RSI\": 10}, \"strongMin\": 75, \"potentialMin\": 60, \"neutralMin\": 40}"),
                adminToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("A weight is needed for MACD."));
        authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON).content("{}"),
                adminToken).andExpect(status().isBadRequest());

        assertThat(count("select coalesce(sum(version), 0) from stock_scores")).isEqualTo(versionsBefore);
        authorized(get("/api/v1/scores/methodology"), userToken)
                .andExpect(jsonPath("$.data.components[0].weight").value(15));
    }

    @Test
    void scoringFollowsTheUsualRulesOfTheApi() throws Exception {
        mockMvc.perform(get("/api/v1/scores")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/scores/methodology")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/stocks/INFY/score")).andExpect(status().isUnauthorized());
        authorized(put("/api/v1/admin/scoring/profile").contentType(MediaType.APPLICATION_JSON)
                .content(DEFAULT_PROFILE), userToken).andExpect(status().isForbidden());
        authorized(post("/api/v1/admin/scoring/recalculate"), userToken).andExpect(status().isForbidden());
        authorized(get("/api/v1/stocks/NOSUCH/score"), userToken).andExpect(status().isNotFound());
        authorized(get("/api/v1/stocks/NOSUCH/scores"), userToken).andExpect(status().isNotFound());
        authorized(get("/api/v1/scores").param("classification", "GREAT"), userToken)
                .andExpect(status().isBadRequest());
        authorized(get("/api/v1/scores").param("size", "500"), userToken).andExpect(status().isBadRequest());
    }

    // --- helpers -----------------------------------------------------------------------------------

    private static String profileBody(int rsi, int macd, int ema, int volume, int pattern, int breakout,
                                      int riskReward, int strong, int potential, int neutral) {
        return """
                {"weights": {"RSI": %d, "MACD": %d, "EMA_TREND": %d, "VOLUME": %d, "PATTERN": %d, "BREAKOUT": %d,
                             "RISK_REWARD": %d},
                 "strongMin": %d, "potentialMin": %d, "neutralMin": %d}
                """.formatted(rsi, macd, ema, volume, pattern, breakout, riskReward, strong, potential, neutral);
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
        String email = "score-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Score Tester", roles);
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
