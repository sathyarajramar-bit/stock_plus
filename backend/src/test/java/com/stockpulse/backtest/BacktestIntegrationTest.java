package com.stockpulse.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Backtests against the database: what was traded must follow from the stored history alone. */
class BacktestIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final String COSTS = "\"brokeragePercent\":0.03,\"taxesPercent\":0.1,\"slippagePercent\":0.05";
    private static final String NO_COSTS = "\"brokeragePercent\":0,\"taxesPercent\":0,\"slippagePercent\":0";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;
    private long strategyId;
    private LocalDate from;
    private LocalDate to;

    @BeforeEach
    void setUp() throws Exception {
        requireMarketData();
        token = signUp();
        strategyId = jdbcTemplate.queryForObject(
                "select id from trading_strategies where name = 'Highest scores'", Long.class);
        to = jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class);
        from = to.minusDays(100);
    }

    @Test
    void aBacktestTradesTheStrategysSignalsAndReportsWhatTheyCameTo() throws Exception {
        String body = run(token, request(from, to, null, 5, "5", "10", 10, COSTS)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.strategyName").value("Highest scores"))
                .andExpect(jsonPath("$.data.entryRule", containsString("Research score of at least 60")))
                .andExpect(jsonPath("$.data.stocksTested").value(33))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.parameters.maxPositions").value(5))
                .andExpect(jsonPath("$.data.symbols.length()").value(0))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        int total = JsonPath.read(body, "$.data.metrics.totalTrades");
        int winning = JsonPath.read(body, "$.data.metrics.winningTrades");
        int losing = JsonPath.read(body, "$.data.metrics.losingTrades");
        assertThat(total).as("the sample history gives this strategy trades").isPositive();
        assertThat(winning + losing).isLessThanOrEqualTo(total);
        assertThat(count("select count(*) from backtest_trades where result_id = " + id)).isEqualTo(total);
        assertThat(count("select count(*) from backtest_trades where result_id = " + id + " and net_pnl > 0"))
                .isEqualTo(winning);

        // The figures follow from the stored trades.
        BigDecimal net = jdbcTemplate.queryForObject(
                "select sum(net_pnl) from backtest_trades where result_id = ?", BigDecimal.class, id);
        BigDecimal costs = jdbcTemplate.queryForObject(
                "select sum(costs) from backtest_trades where result_id = ?", BigDecimal.class, id);
        assertNumber(JsonPath.read(body, "$.data.metrics.netPnl"), net);
        assertNumber(JsonPath.read(body, "$.data.metrics.totalCosts"), costs);
        assertThat(costs).isPositive();
        assertNumber(JsonPath.read(body, "$.data.metrics.finalEquity"), new BigDecimal("1000000").add(net));
        assertNumber(JsonPath.read(body, "$.data.metrics.winRatePercent"),
                BigDecimal.valueOf(winning * 100.0 / total).setScale(2, java.math.RoundingMode.HALF_UP));

        // One equity point per trading day of the period, ending at the final equity.
        List<Map<String, Object>> curve = JsonPath.read(body, "$.data.equityCurve");
        assertThat(curve).hasSize(count("select count(distinct trade_date) from stock_prices where trade_date "
                + "between '" + from + "' and '" + to + "'"));
        assertNumber(curve.get(curve.size() - 1).get("equity"), new BigDecimal("1000000").add(net));
        assertThat(curve.get(curve.size() - 1).get("date")).isEqualTo(to.toString());
        assertThat(((Number) JsonPath.read(body, "$.data.metrics.maxDrawdownPercent")).doubleValue())
                .isBetween(0.0, 100.0);
    }

    @Test
    void noTradeActsOnWhatItCouldNotKnow() throws Exception {
        long id = id(run(token, request(from, to, null, 5, "5", "10", 10, COSTS)).andExpect(status().isCreated()));

        // Every signal day had a score of at least 60 at its close ...
        assertThat(count("""
                select count(*) from backtest_trades t
                where t.result_id = %d and not exists (
                    select 1 from stock_scores c
                    where c.stock_id = t.stock_id and c.trade_date = t.signal_date and c.score >= 60)
                """.formatted(id))).isZero();
        // ... the entry is on the stock's next trading day after the signal, never the signal day itself ...
        assertThat(count("""
                select count(*) from backtest_trades t
                where t.result_id = %d and t.entry_date <> (
                    select min(p.trade_date) from stock_prices p
                    where p.stock_id = t.stock_id and p.trade_date > t.signal_date)
                """.formatted(id))).isZero();
        // ... at that day's open, made worse by the slippage of 0.05% ...
        assertThat(count("""
                select count(*) from backtest_trades t
                join stock_prices p on p.stock_id = t.stock_id and p.trade_date = t.entry_date
                where t.result_id = %d and t.entry_price <> round(p.open_price * 1.0005, 4)
                """.formatted(id))).isZero();
        // ... and every exit price lies within what its day traded at, less the slippage.
        assertThat(count("""
                select count(*) from backtest_trades t
                join stock_prices p on p.stock_id = t.stock_id and p.trade_date = t.exit_date
                where t.result_id = %d
                  and (t.exit_price > p.high_price or t.exit_price < round(p.low_price * 0.9995, 4) - 0.0001)
                """.formatted(id))).isZero();
        // A stop is a loss of about the stop distance and a target a gain of about the target, before costs.
        assertThat(count("select count(*) from backtest_trades where result_id = " + id
                + " and exit_reason = 'STOP_LOSS' and gross_pnl >= 0")).isZero();
        assertThat(count("select count(*) from backtest_trades where result_id = " + id
                + " and exit_reason = 'TARGET' and gross_pnl <= 0")).isZero();
        assertThat(count("select count(*) from backtest_trades where result_id = " + id
                + " and holding_days > 10")).isZero();
        // Never more than five positions at once.
        assertThat(count("""
                select coalesce(max(held), 0) from (
                    select d.trade_date, count(*) held
                    from (select distinct trade_date from stock_prices) d
                    join backtest_trades t on t.result_id = %d and d.trade_date > t.entry_date
                         and d.trade_date < t.exit_date
                    group by d.trade_date) x
                """.formatted(id))).isLessThanOrEqualTo(5);
    }

    @Test
    void withoutCostsNothingIsPaidAndTheSameRequestGivesTheSameResult() throws Exception {
        String first = run(token, request(from, to, null, 3, "5", "10", 10, NO_COSTS)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.metrics.totalCosts").value(0))
                .andReturn().getResponse().getContentAsString();
        String second = run(token, request(from, to, null, 3, "5", "10", 10, NO_COSTS))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Object>read(second, "$.data.metrics")).isEqualTo(JsonPath.<Object>read(first, "$.data.metrics"));
        assertThat(JsonPath.<Object>read(second, "$.data.equityCurve"))
                .isEqualTo(JsonPath.<Object>read(first, "$.data.equityCurve"));
    }

    @Test
    void aBacktestCanBeLimitedToNamedStocks() throws Exception {
        String body = run(token, request(from, to, "[\"tcs\",\"INFY\"]", 2, null, null, 5, COSTS))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.stocksTested").value(2))
                .andExpect(jsonPath("$.data.symbols[0]").value("INFY"))
                .andExpect(jsonPath("$.data.symbols[1]").value("TCS"))
                .andExpect(jsonPath("$.data.parameters.stopLossPercent").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.data.id")).longValue();

        assertThat(count("select count(*) from backtest_trades t join stocks s on s.id = t.stock_id "
                + "where t.result_id = " + id + " and s.symbol not in ('TCS', 'INFY')")).isZero();
        // Without a stop or a target, every trade ends with the holding period or the tested period.
        assertThat(count("select count(*) from backtest_trades where result_id = " + id
                + " and exit_reason not in ('TIME', 'END_OF_DATA')")).isZero();
    }

    @Test
    void tradesAreListedInTheOrderTheyWereClosed() throws Exception {
        long id = id(run(token, request(from, to, null, 5, "5", "10", 10, COSTS)).andExpect(status().isCreated()));

        String body = mockMvc.perform(auth(get("/api/v1/backtests/" + id + "/trades").param("size", "5"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sequence").value(1))
                .andExpect(jsonPath("$.data[0].symbol").isNotEmpty())
                .andExpect(jsonPath("$.data[0].exitReasonLabel").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        assertThat(((Number) JsonPath.read(body, "$.meta.totalElements")).intValue())
                .isEqualTo(count("select count(*) from backtest_trades where result_id = " + id));
        List<String> exits = JsonPath.read(body, "$.data[*].exitDate");
        assertThat(exits).isSorted();
    }

    @Test
    void invalidRequestsAreRefused() throws Exception {
        run(token, request(to, from, null, 5, "5", "10", 10, COSTS)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message", containsString("must end after it starts")));
        run(token, request(from, LocalDate.now().plusDays(3), null, 5, "5", "10", 10, COSTS))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message", containsString("future")));
        run(token, request(to.minusYears(6), to, null, 5, "5", "10", 10, COSTS)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message", containsString("at most 5 years")));
        run(token, request(to.minusYears(4), to.minusYears(3), null, 5, "5", "10", 10, COSTS))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message", containsString("No prices are stored")));
        run(token, request(from, to, null, 0, "5", "10", 10, COSTS)).andExpect(status().isBadRequest());
        run(token, request(from, to, null, 5, "95", "10", 10, COSTS)).andExpect(status().isBadRequest());
        run(token, request(from, to, null, 5, "5", "10", 0, COSTS)).andExpect(status().isBadRequest());
        run(token, request(from, to, null, 5, "5", "10", 10, COSTS.replace("0.03", "-1")))
                .andExpect(status().isBadRequest());
        run(token, request(from, to, "[\"NOSUCH\"]", 5, "5", "10", 10, COSTS)).andExpect(status().isNotFound());
        run(token, request(from, to, null, 5, "5", "10", 10, COSTS).replace("\"strategyId\":" + strategyId,
                "\"strategyId\":999999")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/backtests").contentType(MediaType.APPLICATION_JSON)
                .content(request(from, to, null, 5, "5", "10", 10, COSTS))).andExpect(status().isUnauthorized());

        mockMvc.perform(auth(get("/api/v1/backtests"), token)).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void resultsBelongToTheirUserAndAreDeletedWithTheirTrades() throws Exception {
        long first = id(run(token, request(from, to, null, 5, "5", "10", 10, COSTS)).andExpect(status().isCreated()));
        long second = id(run(token, request(from, to, null, 2, null, "8", 5, COSTS)).andExpect(status().isCreated()));

        mockMvc.perform(auth(get("/api/v1/backtests"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(second))
                .andExpect(jsonPath("$.data[1].id").value(first))
                .andExpect(jsonPath("$.data[1].strategyName").value("Highest scores"))
                .andExpect(jsonPath("$.meta.totalElements").value(2));

        String other = signUp();
        mockMvc.perform(auth(get("/api/v1/backtests"), other)).andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(auth(get("/api/v1/backtests/" + first), other)).andExpect(status().isNotFound());
        mockMvc.perform(auth(get("/api/v1/backtests/" + first + "/trades"), other)).andExpect(status().isNotFound());
        mockMvc.perform(auth(delete("/api/v1/backtests/" + first), other)).andExpect(status().isNotFound());

        mockMvc.perform(auth(get("/api/v1/backtests/" + first), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metrics.totalTrades").isNumber())
                .andExpect(jsonPath("$.data.equityCurve").isArray());
        mockMvc.perform(auth(delete("/api/v1/backtests/" + first), token)).andExpect(status().isOk());
        mockMvc.perform(auth(get("/api/v1/backtests/" + first), token)).andExpect(status().isNotFound());
        assertThat(count("select count(*) from backtest_trades where result_id = " + first)).isZero();
    }

    @Test
    void defaultsDescribeTheFormAndTheStoredHistory() throws Exception {
        mockMvc.perform(auth(get("/api/v1/backtests/defaults"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parameters.initialCapital").value(1000000))
                .andExpect(jsonPath("$.data.maxYears").value(5))
                .andExpect(jsonPath("$.data.latestDate").value(to.toString()))
                .andExpect(jsonPath("$.data.earliestDate").value(jdbcTemplate.queryForObject(
                        "select min(trade_date)::text from stock_prices", String.class)))
                .andExpect(jsonPath("$.data.rules[0]", containsString("next trading day's open")));
    }

    private String request(LocalDate first, LocalDate last, String symbols, int positions, String stop,
                           String target, int days, String costs) {
        return "{\"strategyId\":" + strategyId + ",\"from\":\"" + first + "\",\"to\":\"" + last + "\""
                + (symbols == null ? "" : ",\"symbols\":" + symbols)
                + ",\"parameters\":{\"initialCapital\":1000000,\"maxPositions\":" + positions
                + (stop == null ? "" : ",\"stopLossPercent\":" + stop)
                + (target == null ? "" : ",\"targetPercent\":" + target)
                + ",\"maxHoldingDays\":" + days + "," + costs + "}}";
    }

    private ResultActions run(String as, String content) throws Exception {
        return mockMvc.perform(auth(post("/api/v1/backtests"), as).contentType(MediaType.APPLICATION_JSON)
                .content(content));
    }

    private static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id"))
                .longValue();
    }

    private static void assertNumber(Object actual, BigDecimal expected) {
        assertThat(new BigDecimal(actual.toString())).isEqualByComparingTo(expected);
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private String signUp() throws Exception {
        String email = "bt-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Backtest Tester", List.of(RoleName.USER));
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }
}
