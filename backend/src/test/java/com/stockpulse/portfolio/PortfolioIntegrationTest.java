package com.stockpulse.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.math.RoundingMode;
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

class PortfolioIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final String D1 = "2026-01-05";
    private static final String D2 = "2026-01-12";
    private static final String D3 = "2026-01-19";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;
    private long portfolioId;

    @BeforeEach
    void setUp() throws Exception {
        requireMarketData();
        token = signUp();
        portfolioId = create(token, "Long term");
    }

    @Test
    void aNewPortfolioIsEmpty() throws Exception {
        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Long term"))
                .andExpect(jsonPath("$.data.holdings.length()").value(0))
                .andExpect(jsonPath("$.data.summary.investedAmount").value(0))
                .andExpect(jsonPath("$.data.summary.marketValue").value(0))
                .andExpect(jsonPath("$.data.summary.unrealizedPnlPercent").doesNotExist())
                .andExpect(jsonPath("$.data.priceDate").doesNotExist())
                .andExpect(jsonPath("$.data.transactionCount").value(0));
        mockMvc.perform(auth(get("/api/v1/portfolios"), token))
                .andExpect(jsonPath("$.data[0].openPositions").value(0));
    }

    @Test
    void tradesAddUpToHoldingsValuedAtTheLatestClose() throws Exception {
        trade("RELIANCE", "BUY", D1, 10, "100", "20").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.symbol").value("RELIANCE"))
                .andExpect(jsonPath("$.data.amount").value(1000.00));
        trade("RELIANCE", "BUY", D2, 30, "120", "0").andExpect(status().isCreated());
        trade("RELIANCE", "SELL", D3, 10, "130", "15").andExpect(status().isCreated());
        trade("TCS", "BUY", D1, 5, "3000.5", null).andExpect(status().isCreated());

        String body = mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.holdings.length()").value(2))
                .andExpect(jsonPath("$.data.transactionCount").value(4))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andReturn().getResponse().getContentAsString();

        // RELIANCE: 4620 paid for 40 → average 115.50; 10 sold at 130 less 15 → realised 130.00; 30 left at 3465.
        Map<String, Object> reliance = holding(body, "RELIANCE");
        assertThat(reliance.get("quantity")).isEqualTo(30);
        assertNumber(reliance.get("averageCost"), "115.5");
        assertNumber(reliance.get("investedAmount"), "3465.00");
        assertNumber(reliance.get("realizedPnl"), "130.00");

        BigDecimal relianceClose = latestClose("RELIANCE", 0);
        BigDecimal reliancePrevious = latestClose("RELIANCE", 1);
        BigDecimal relianceValue = relianceClose.multiply(BigDecimal.valueOf(30)).setScale(2, RoundingMode.HALF_UP);
        assertNumber(reliance.get("close"), relianceClose.toPlainString());
        assertNumber(reliance.get("marketValue"), relianceValue.toPlainString());
        assertNumber(reliance.get("unrealizedPnl"), relianceValue.subtract(new BigDecimal("3465.00")).toPlainString());
        assertNumber(reliance.get("dayChange"), relianceClose.subtract(reliancePrevious)
                .multiply(BigDecimal.valueOf(30)).setScale(2, RoundingMode.HALF_UP).toPlainString());

        BigDecimal tcsValue = latestClose("TCS", 0).multiply(BigDecimal.valueOf(5)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalValue = relianceValue.add(tcsValue);
        BigDecimal invested = new BigDecimal("3465.00").add(new BigDecimal("15002.50"));
        assertNumber(JsonPath.read(body, "$.data.summary.investedAmount"), invested.toPlainString());
        assertNumber(JsonPath.read(body, "$.data.summary.marketValue"), totalValue.toPlainString());
        assertNumber(JsonPath.read(body, "$.data.summary.unrealizedPnl"),
                totalValue.subtract(invested).toPlainString());
        assertNumber(JsonPath.read(body, "$.data.summary.unrealizedPnlPercent"),
                totalValue.subtract(invested).multiply(BigDecimal.valueOf(100))
                        .divide(invested, 2, RoundingMode.HALF_UP).toPlainString());
        assertNumber(JsonPath.read(body, "$.data.summary.realizedPnl"), "130.00");
        assertNumber(JsonPath.read(body, "$.data.summary.chargesPaid"), "35.00");
        assertNumber(reliance.get("allocationPercent"), relianceValue.multiply(BigDecimal.valueOf(100))
                .divide(totalValue, 2, RoundingMode.HALF_UP).toPlainString());
        assertThat(JsonPath.<String>read(body, "$.data.priceDate")).isEqualTo(jdbcTemplate.queryForObject(
                "select max(trade_date)::text from stock_prices", String.class));
        // Largest value first.
        List<String> order = JsonPath.read(body, "$.data.holdings[*].symbol");
        assertThat(order).containsExactly(relianceValue.compareTo(tcsValue) > 0
                ? new String[] {"RELIANCE", "TCS"} : new String[] {"TCS", "RELIANCE"});

        // The stored holding is what the trades add up to.
        Map<String, Object> row = jdbcTemplate.queryForMap("""
                select h.quantity, h.average_cost, h.invested_amount, h.realized_pnl, h.charges_paid
                from portfolio_holdings h join stocks s on s.id = h.stock_id
                where h.portfolio_id = ? and s.symbol = 'RELIANCE'
                """, portfolioId);
        assertThat(row.get("quantity")).isEqualTo(30L);
        assertThat((BigDecimal) row.get("average_cost")).isEqualByComparingTo("115.5");
        assertThat((BigDecimal) row.get("charges_paid")).isEqualByComparingTo("35.00");

        mockMvc.perform(auth(get("/api/v1/portfolios"), token))
                .andExpect(jsonPath("$.data[0].openPositions").value(2))
                .andExpect(jsonPath("$.data[0].investedAmount").value(invested.doubleValue()));
    }

    @Test
    void sharesThatAreNotHeldCannotBeSold() throws Exception {
        trade("INFY", "SELL", D1, 1, "1500", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message", containsString("none were held")));

        trade("INFY", "BUY", D2, 10, "1500", "0").andExpect(status().isCreated());
        trade("INFY", "SELL", D3, 11, "1600", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message", containsString("only 10 were held")));
        // A sale dated before the purchase sells shares that were not held yet.
        trade("INFY", "SELL", D1, 5, "1600", "0").andExpect(status().isConflict());

        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(jsonPath("$.data.transactionCount").value(1))
                .andExpect(jsonPath("$.data.holdings[0].quantity").value(10));
    }

    @Test
    void aBackdatedTradeIsCheckedAgainstTheLaterOnes() throws Exception {
        trade("INFY", "BUY", D1, 10, "1500", "0").andExpect(status().isCreated());
        trade("INFY", "SELL", D3, 10, "1600", "0").andExpect(status().isCreated());

        // Selling 4 in between would leave the later sale of 10 with only 6.
        trade("INFY", "SELL", D2, 4, "1550", "0").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message", containsString("would exceed the 6 held")));
        // Buying 4 more in between is fine and leaves 4.
        trade("INFY", "BUY", D2, 4, "1550", "0").andExpect(status().isCreated());

        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(jsonPath("$.data.holdings[0].quantity").value(4));
    }

    @Test
    void aSoldOutStockBecomesAClosedPosition() throws Exception {
        trade("TCS", "BUY", D1, 2, "3000", "10").andExpect(status().isCreated());
        trade("TCS", "SELL", D2, 2, "3100", "10").andExpect(status().isCreated());

        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(jsonPath("$.data.holdings.length()").value(0))
                .andExpect(jsonPath("$.data.closedPositions.length()").value(1))
                .andExpect(jsonPath("$.data.closedPositions[0].symbol").value("TCS"))
                .andExpect(jsonPath("$.data.closedPositions[0].realizedPnl").value(180.00))
                .andExpect(jsonPath("$.data.summary.realizedPnl").value(180.00))
                .andExpect(jsonPath("$.data.summary.investedAmount").value(0));
    }

    @Test
    void removingATradeBringsThePositionUpToDate() throws Exception {
        long buy = id(trade("TCS", "BUY", D1, 10, "3000", "0").andExpect(status().isCreated()));
        long sell = id(trade("TCS", "SELL", D2, 4, "3100", "0").andExpect(status().isCreated()));

        mockMvc.perform(auth(delete("/api/v1/portfolios/" + portfolioId + "/transactions/" + buy), token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message", containsString("Remove that sale first")));

        mockMvc.perform(auth(delete("/api/v1/portfolios/" + portfolioId + "/transactions/" + sell), token))
                .andExpect(status().isOk());
        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(jsonPath("$.data.holdings[0].quantity").value(10))
                .andExpect(jsonPath("$.data.holdings[0].realizedPnl").value(0));

        mockMvc.perform(auth(delete("/api/v1/portfolios/" + portfolioId + "/transactions/" + buy), token))
                .andExpect(status().isOk());
        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(jsonPath("$.data.holdings.length()").value(0))
                .andExpect(jsonPath("$.data.closedPositions.length()").value(0));
        assertThat(jdbcTemplate.queryForObject("select count(*) from portfolio_holdings where portfolio_id = ?",
                Integer.class, portfolioId)).isZero();
        mockMvc.perform(auth(delete("/api/v1/portfolios/" + portfolioId + "/transactions/" + buy), token))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidTradesAreRefused() throws Exception {
        trade("TCS", "BUY", LocalDate.now().plusDays(3).toString(), 1, "3000", "0")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message", containsString("cannot be in the future")));
        trade("TCS", "BUY", D1, 0, "3000", "0").andExpect(status().isBadRequest());
        trade("TCS", "BUY", D1, 1, "0", "0").andExpect(status().isBadRequest());
        trade("TCS", "BUY", D1, 1, "10.12345", "0").andExpect(status().isBadRequest());
        trade("TCS", "BUY", D1, 1, "3000", "-1").andExpect(status().isBadRequest());
        trade("NOSUCH", "BUY", D1, 1, "10", "0").andExpect(status().isNotFound());
        mockMvc.perform(auth(post("/api/v1/portfolios/" + portfolioId + "/transactions"), token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"TCS\",\"type\":\"HOLD\",\"tradeDate\":\"2026-01-05\","
                                + "\"quantity\":1,\"price\":10}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId), token))
                .andExpect(jsonPath("$.data.transactionCount").value(0));
    }

    @Test
    void tradesAreListedNewestFirstInPages() throws Exception {
        trade("TCS", "BUY", D1, 1, "3000", "0").andExpect(status().isCreated());
        trade("INFY", "BUY", D3, 2, "1500", "0").andExpect(status().isCreated());
        trade("TCS", "BUY", D2, 3, "3010", "0").andExpect(status().isCreated());

        mockMvc.perform(auth(get("/api/v1/portfolios/" + portfolioId + "/transactions").param("size", "2"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].symbol").value("INFY"))
                .andExpect(jsonPath("$.data[0].stockName").value("Infosys Ltd"))
                .andExpect(jsonPath("$.data[1].tradeDate").value(D2))
                .andExpect(jsonPath("$.meta.totalElements").value(3))
                .andExpect(jsonPath("$.meta.totalPages").value(2));
    }

    @Test
    void aUserCannotSeeOrChangeAnotherUsersPortfolio() throws Exception {
        long transaction = id(trade("TCS", "BUY", D1, 1, "3000", "0").andExpect(status().isCreated()));
        String other = signUp();
        String base = "/api/v1/portfolios/" + portfolioId;

        mockMvc.perform(auth(get("/api/v1/portfolios"), other)).andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(auth(get(base), other)).andExpect(status().isNotFound());
        mockMvc.perform(auth(get(base + "/transactions"), other)).andExpect(status().isNotFound());
        mockMvc.perform(auth(post(base + "/transactions"), other).contentType(MediaType.APPLICATION_JSON)
                .content(tradeJson("TCS", "BUY", D1, 1, "3000", "0"))).andExpect(status().isNotFound());
        mockMvc.perform(auth(delete(base + "/transactions/" + transaction), other)).andExpect(status().isNotFound());
        mockMvc.perform(auth(put(base), other).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Mine now\"}")).andExpect(status().isNotFound());
        mockMvc.perform(auth(delete(base), other)).andExpect(status().isNotFound());
        mockMvc.perform(get(base)).andExpect(status().isUnauthorized());

        // A trade of one portfolio cannot be removed through another portfolio of the same user.
        long second = create(token, "Second");
        mockMvc.perform(auth(delete("/api/v1/portfolios/" + second + "/transactions/" + transaction), token))
                .andExpect(status().isNotFound());
        mockMvc.perform(auth(get(base), token)).andExpect(jsonPath("$.data.transactionCount").value(1));
    }

    @Test
    void portfoliosAreRenamedAndDeletedWithTheirTrades() throws Exception {
        trade("TCS", "BUY", D1, 1, "3000", "0").andExpect(status().isCreated());

        mockMvc.perform(auth(post("/api/v1/portfolios"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"long TERM\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(auth(put("/api/v1/portfolios/" + portfolioId), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Retirement\",\"description\":\"Do not touch\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Retirement"))
                .andExpect(jsonPath("$.data.holdings.length()").value(1));

        mockMvc.perform(auth(delete("/api/v1/portfolios/" + portfolioId), token)).andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from portfolio_transactions where portfolio_id = ?", Integer.class, portfolioId))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from portfolio_holdings where portfolio_id = ?", Integer.class, portfolioId))
                .isZero();
    }

    private BigDecimal latestClose(String symbol, int daysBack) {
        return jdbcTemplate.queryForObject("""
                select p.close_price from stock_prices p join stocks s on s.id = p.stock_id
                where s.symbol = ? order by p.trade_date desc offset ? limit 1
                """, BigDecimal.class, symbol, daysBack);
    }

    private static Map<String, Object> holding(String body, String symbol) {
        List<Map<String, Object>> found = JsonPath.read(body, "$.data.holdings[?(@.symbol == '" + symbol + "')]");
        assertThat(found).hasSize(1);
        return found.get(0);
    }

    private static void assertNumber(Object actual, String expected) {
        assertThat(new BigDecimal(actual.toString())).isEqualByComparingTo(expected);
    }

    private ResultActions trade(String symbol, String type, String date, long quantity, String price,
                                String charges) throws Exception {
        return mockMvc.perform(auth(post("/api/v1/portfolios/" + portfolioId + "/transactions"), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(tradeJson(symbol, type, date, quantity, price, charges)));
    }

    private static String tradeJson(String symbol, String type, String date, long quantity, String price,
                                    String charges) {
        return "{\"symbol\":\"%s\",\"type\":\"%s\",\"tradeDate\":\"%s\",\"quantity\":%d,\"price\":%s%s}"
                .formatted(symbol, type, date, quantity, price, charges == null ? "" : ",\"charges\":" + charges);
    }

    private static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.data.id"))
                .longValue();
    }

    private long create(String as, String name) throws Exception {
        String body = mockMvc.perform(auth(post("/api/v1/portfolios"), as).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private String signUp() throws Exception {
        String email = "pf-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Portfolio Tester", List.of(RoleName.USER));
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }
}
