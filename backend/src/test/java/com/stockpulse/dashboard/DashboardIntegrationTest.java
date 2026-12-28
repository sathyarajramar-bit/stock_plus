package com.stockpulse.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** The dashboard against the database: its figures must equal what independent SQL gives. */
class DashboardIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";

    /**
     * Each stock's change on the latest day, as the database works it out. Whether a stock rose or
     * fell goes by the change itself: a tiny move can round to 0.00 percent.
     */
    private static final String CHANGES = """
            with last_day as (select max(trade_date) d from stock_prices),
            ranked as (select p.stock_id, p.trade_date, p.close_price, p.volume,
                              lag(p.close_price) over (partition by p.stock_id order by p.trade_date) prev
                       from stock_prices p)
            select s.symbol, s.sector, r.volume, r.close_price - r.prev change,
                   round((r.close_price - r.prev) * 100 / r.prev, 2) change_percent
            from ranked r join stocks s on s.id = r.stock_id, last_day
            where r.trade_date = last_day.d and r.prev is not null
            """;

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

    private String token;
    private LocalDate lastDay;
    private String body;

    @BeforeEach
    void setUp() throws Exception {
        String email = "dash-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Dashboard Tester", List.of(RoleName.USER));
        String login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token = JsonPath.read(login, "$.data.accessToken");

        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (!runRepository.findByStatus(SyncStatus.RUNNING).isEmpty()) {
            assertThat(Instant.now()).isBefore(deadline);
            Thread.sleep(100);
        }
        MarketDataSyncRun run = syncService.start(SyncTrigger.MANUAL, "test", null, null);
        syncService.execute(run.getId());
        lastDay = jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class);
        body = mockMvc.perform(get("/api/v1/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exchange").value("NSE"))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void theDashboardDescribesTheLatestTradingDay() {
        assertThat(JsonPath.<String>read(body, "$.data.tradeDate")).isEqualTo(lastDay.toString());
        assertThat(JsonPath.<Boolean>read(body, "$.data.sampleData")).isTrue();
        assertThat(JsonPath.<Integer>read(body, "$.data.stocksTracked")).isEqualTo(33);
    }

    @Test
    void breadthEqualsTheCountsOfRisersAndFallers() {
        int advancing = count("select count(*) from (" + CHANGES + ") c where change > 0");
        int declining = count("select count(*) from (" + CHANGES + ") c where change < 0");

        assertThat(JsonPath.<Integer>read(body, "$.data.breadth.advancing")).isEqualTo(advancing);
        assertThat(JsonPath.<Integer>read(body, "$.data.breadth.declining")).isEqualTo(declining);
        assertThat(JsonPath.<Integer>read(body, "$.data.breadth.unchanged")).isEqualTo(33 - advancing - declining);
        assertThat(JsonPath.<Integer>read(body, "$.data.breadth.withoutChange")).isZero();
    }

    @Test
    void moversEqualTheLargestMovesOfTheDay() {
        List<String> gainers = jdbcTemplate.queryForList("select symbol from (" + CHANGES + ") c "
                + "where change > 0 order by change_percent desc, symbol limit 5", String.class);
        List<String> losers = jdbcTemplate.queryForList("select symbol from (" + CHANGES + ") c "
                + "where change < 0 order by change_percent, symbol limit 5", String.class);
        List<String> active = jdbcTemplate.queryForList("select symbol from (" + CHANGES + ") c "
                + "order by volume desc, symbol limit 5", String.class);

        assertThat(JsonPath.<List<String>>read(body, "$.data.gainers[*].symbol")).isEqualTo(gainers);
        assertThat(JsonPath.<List<String>>read(body, "$.data.losers[*].symbol")).isEqualTo(losers);
        assertThat(JsonPath.<List<String>>read(body, "$.data.mostActive[*].symbol")).isEqualTo(active);
        if (!gainers.isEmpty()) {
            Number top = jdbcTemplate.queryForObject("select max(change_percent) from (" + CHANGES + ") c",
                    java.math.BigDecimal.class);
            assertThat(JsonPath.<Number>read(body, "$.data.gainers[0].changePercent").doubleValue())
                    .isEqualTo(top.doubleValue());
            assertThat(JsonPath.<String>read(body, "$.data.gainers[0].name")).isNotBlank();
        }
    }

    @Test
    void sectorsEqualTheAverageMovePerSector() {
        List<Map<String, Object>> expected = jdbcTemplate.queryForList("select sector, count(*) stocks, "
                + "round(avg(change_percent), 2) average from (" + CHANGES + ") c group by sector "
                + "order by round(avg(change_percent), 2) desc, sector");

        List<Map<String, Object>> sectors = JsonPath.read(body, "$.data.sectors");

        assertThat(sectors).hasSameSizeAs(expected);
        for (int i = 0; i < expected.size(); i++) {
            assertThat(sectors.get(i).get("sector")).isEqualTo(expected.get(i).get("sector"));
            assertThat(((Number) sectors.get(i).get("stocks")).longValue())
                    .isEqualTo(((Number) expected.get(i).get("stocks")).longValue());
            assertThat(((Number) sectors.get(i).get("averageChangePercent")).doubleValue())
                    .isEqualTo(((Number) expected.get(i).get("average")).doubleValue());
        }
    }

    @Test
    void scoresPatternsAndWatchlistsComeFromWhatIsStored() {
        assertThat(JsonPath.<String>read(body, "$.data.scores.tradeDate")).isEqualTo(lastDay.toString());
        List<String> top = jdbcTemplate.queryForList("select s.symbol from stock_scores c join stocks s "
                + "on s.id = c.stock_id where c.trade_date = ? order by c.score desc, s.symbol limit 5",
                String.class, lastDay);
        assertThat(JsonPath.<List<String>>read(body, "$.data.scores.top[*].symbol")).isEqualTo(top);
        int strong = count("select count(*) from stock_scores where trade_date = '" + lastDay
                + "' and classification = 'STRONG_CANDIDATE'");
        assertThat(JsonPath.<Integer>read(body, "$.data.scores.stocksByClassification.STRONG_CANDIDATE"))
                .isEqualTo(strong);

        int patterns = count("select count(*) from detected_patterns where detected_date = '" + lastDay + "'");
        int reported = JsonPath.<Integer>read(body, "$.data.patterns.bullish")
                + JsonPath.<Integer>read(body, "$.data.patterns.bearish")
                + JsonPath.<Integer>read(body, "$.data.patterns.neutral");
        assertThat(reported).isEqualTo(patterns);

        List<Map<String, Object>> watchlists = JsonPath.read(body, "$.data.watchlists");
        assertThat(watchlists).extracting(each -> each.get("strategyName")).containsExactly("Highest scores",
                "Trend with momentum", "Breakout on volume", "Oversold with a bullish pattern");
        for (Map<String, Object> watchlist : watchlists) {
            int selected = count("select count(*) from stock_analysis where strategy_id = "
                    + watchlist.get("strategyId") + " and trade_date = '" + lastDay + "' and selected");
            assertThat(watchlist.get("stocksSelected")).isEqualTo(selected);
            assertThat(watchlist.get("tradeDate")).isEqualTo(lastDay.toString());
            assertThat((List<?>) watchlist.get("symbols")).hasSize(Math.min(selected, 5));
        }
        assertThat(JsonPath.<String>read(body, "$.data.dataStatus.lastSync.status")).isEqualTo("SUCCESS");
        assertThat(JsonPath.<String>read(body, "$.data.dataStatus.lastAnalysis.status")).isEqualTo("SUCCESS");
        assertThat(JsonPath.<String>read(body, "$.data.dataStatus.lastAnalysis.finishedAt")).isNotBlank();
    }

    @Test
    void theDashboardNeedsASignedInUser() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard").param("exchange", "MOON")
                .header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest());
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
