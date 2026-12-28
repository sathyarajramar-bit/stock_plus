package com.stockpulse.screener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import com.stockpulse.screener.core.ScreenField;
import com.stockpulse.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * Screening end to end. The expected matches are worked out by SQL over the
 * stored rows, independently of the evaluator, and compared with the API's answer.
 */
class ScreenerIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final String EVERY_STOCK = compare("CLOSE", "GREATER_THAN", "\"value\": 0");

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
    @Autowired
    private JsonMapper jsonMapper;

    private String userToken;
    private LocalDate lastDay;

    @BeforeEach
    void setUp() throws Exception {
        userToken = signIn();
        awaitNoRunningSync();
        // A sync brings prices and, through its finished event, indicators and patterns up to date.
        runSync(null);
        lastDay = jdbcTemplate.queryForObject("select max(trade_date) from stock_prices", LocalDate.class);
    }

    // --- conditions against the stored data --------------------------------------------------------

    @Test
    void aFieldComparedWithANumberMatchesTheStocksTheDatabaseHolds() throws Exception {
        // The middle RSI of the day, so that some stocks are on either side of it.
        BigDecimal threshold = jdbcTemplate.queryForObject("select percentile_disc(0.5) within group "
                + "(order by rsi_14) from technical_indicators where trade_date = ?", BigDecimal.class, lastDay);
        List<String> expected = symbols("select s.symbol from technical_indicators t join stocks s "
                + "on s.id = t.stock_id where t.trade_date = ? and t.rsi_14 < ? order by s.symbol", lastDay, threshold);

        String body = run(all(compare("RSI_14", "LESS_THAN", "\"value\": " + threshold)), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exchange").value("NSE"))
                .andExpect(jsonPath("$.data.timeframe").value("DAILY"))
                .andExpect(jsonPath("$.data.tradeDate").value(lastDay.toString()))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andExpect(jsonPath("$.data.summary").value("RSI (14) is below "
                        + threshold.stripTrailingZeros().toPlainString()))
                .andExpect(jsonPath("$.data.stocksScreened").value(33))
                .andExpect(jsonPath("$.data.stocksMatched").value(expected.size()))
                .andExpect(jsonPath("$.data.stocksWithoutCurrentData").value(0))
                .andExpect(jsonPath("$.data.stocksMissingData").value(0))
                .andExpect(jsonPath("$.meta.totalElements").value(expected.size()))
                .andExpect(jsonPath("$.data.matches[0].stockName").isString())
                .andExpect(jsonPath("$.data.matches[0].sampleData").value(true))
                .andExpect(jsonPath("$.data.matches[0].close").isNumber())
                .andExpect(jsonPath("$.data.matches[0].volume").isNumber())
                .andExpect(jsonPath("$.data.matches[0].values.RSI_14").isNumber())
                .andReturn().getResponse().getContentAsString();

        assertThat(expected).isNotEmpty().hasSizeLessThan(33);
        assertThat(matchedSymbols(body)).isEqualTo(expected);
        String reason = JsonPath.read(body, "$.data.matches[0].reasons[0]");
        assertThat(reason).startsWith("RSI (14) ").contains(" is below ");
    }

    @Test
    void aFieldComparedWithAnotherFieldMatchesTheStocksTheDatabaseHolds() throws Exception {
        List<String> expected = symbols("select s.symbol from technical_indicators t join stocks s "
                + "on s.id = t.stock_id where t.trade_date = ? and t.ema_20 > t.ema_50 order by s.symbol", lastDay);

        String body = run(all(compare("EMA_20", "GREATER_THAN", "\"compareTo\": \"EMA_50\"")), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary").value("EMA (20) is above EMA (50)"))
                .andReturn().getResponse().getContentAsString();

        assertThat(matchedSymbols(body)).isEqualTo(expected);
    }

    @Test
    void volumeAgainstAMultipleOfItsAverageMatchesTheStocksTheDatabaseHolds() throws Exception {
        List<String> expected = symbols("select s.symbol from stock_prices p join technical_indicators t "
                + "on t.stock_id = p.stock_id and t.trade_date = p.trade_date join stocks s on s.id = p.stock_id "
                + "where p.trade_date = ? and p.volume > 1.1 * t.avg_volume_20 order by s.symbol", lastDay);

        String body = run(all(compare("VOLUME", "GREATER_THAN",
                "\"compareTo\": \"AVG_VOLUME_20\", \"multiplier\": 1.1")), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary").value("Volume is above 1.1 × Average volume (20)"))
                .andReturn().getResponse().getContentAsString();

        assertThat(matchedSymbols(body)).isEqualTo(expected);
    }

    @Test
    void aMacdCrossIsFoundOnTheDayItHappensAndOnlyThen() throws Exception {
        String crosses = """
                with days as (
                    select t.stock_id, t.trade_date, t.macd, t.macd_signal,
                           lag(t.macd) over w as macd_before, lag(t.macd_signal) over w as signal_before
                    from technical_indicators t
                    window w as (partition by t.stock_id order by t.trade_date))
                select d.trade_date, s.symbol from days d join stocks s on s.id = d.stock_id
                where d.macd_before <= d.signal_before and d.macd > d.macd_signal
                """;
        LocalDate day = jdbcTemplate.queryForObject("select max(trade_date) from (" + crosses + ") found",
                LocalDate.class);
        assertThat(day).as("the sample history holds a MACD cross").isNotNull();
        List<String> expected = symbols("select symbol from (" + crosses + ") found where trade_date = ? "
                + "order by symbol", day);

        String body = run(all(compare("MACD", "CROSSES_ABOVE", "\"compareTo\": \"MACD_SIGNAL\"")), day)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").value(day.toString()))
                .andReturn().getResponse().getContentAsString();

        assertThat(matchedSymbols(body)).isEqualTo(expected);
        String reason = JsonPath.read(body, "$.data.matches[0].reasons[0]");
        assertThat(reason).startsWith("MACD line crossed above MACD signal line: ").endsWith(" on " + day + ".");
    }

    /** "Price crossing a resistance level": the close passes the highest high of the 20 days before. */
    @Test
    void aCloseCrossingItsTwentyDayHighIsFoundOnTheDayItHappens() throws Exception {
        String crosses = """
                with levels as (
                    select p.stock_id, p.trade_date, p.close_price,
                           max(p.high_price) over prior as high_20, count(*) over prior as days_20
                    from stock_prices p
                    window prior as (partition by p.stock_id order by p.trade_date
                                     rows between 20 preceding and 1 preceding)),
                days as (
                    select l.*, lag(l.close_price) over w as close_before, lag(l.high_20) over w as high_before,
                           lag(l.days_20) over w as days_before
                    from levels l
                    window w as (partition by l.stock_id order by l.trade_date))
                select d.trade_date, s.symbol from days d join stocks s on s.id = d.stock_id
                where d.days_20 = 20 and d.days_before = 20
                  and d.close_before <= d.high_before and d.close_price > d.high_20
                """;
        LocalDate day = jdbcTemplate.queryForObject("select max(trade_date) from (" + crosses + ") found",
                LocalDate.class);
        assertThat(day).as("the sample history holds a close above a 20-day high").isNotNull();
        List<String> expected = symbols("select symbol from (" + crosses + ") found where trade_date = ? "
                + "order by symbol", day);

        String body = run(all(compare("CLOSE", "CROSSES_ABOVE", "\"compareTo\": \"HIGHEST_HIGH_20\"")), day)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary").value("Close crossed above 20-day high"))
                .andExpect(jsonPath("$.data.stocksMissingData").value(0))
                .andReturn().getResponse().getContentAsString();

        assertThat(matchedSymbols(body)).isEqualTo(expected);
    }

    @Test
    void aPatternConditionLooksBackOverTheStocksTradingDays() throws Exception {
        String busiest = jdbcTemplate.queryForObject("select pattern from detected_patterns group by pattern "
                + "order by count(*) desc, pattern limit 1", String.class);
        LocalDate fifthDayBack = jdbcTemplate.queryForObject("select min(trade_date) from (select distinct "
                + "trade_date from stock_prices order by trade_date desc limit 5) recent", LocalDate.class);
        List<String> expected = symbols("select distinct s.symbol from detected_patterns d join stocks s "
                + "on s.id = d.stock_id where d.pattern = ? and d.detected_date >= ? order by s.symbol",
                busiest, fifthDayBack);
        List<String> expectedOnTheDay = symbols("select distinct s.symbol from detected_patterns d join stocks s "
                + "on s.id = d.stock_id where d.pattern = ? and d.detected_date = ? order by s.symbol",
                busiest, lastDay);

        String body = run(all("{\"type\": \"PATTERN\", \"pattern\": \"" + busiest + "\", \"withinDays\": 5}"), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String onTheDay = run(all("{\"type\": \"PATTERN\", \"pattern\": \"" + busiest + "\", \"withinDays\": 1}"),
                null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(expected).isNotEmpty();
        assertThat(matchedSymbols(body)).isEqualTo(expected);
        assertThat(matchedSymbols(onTheDay)).isEqualTo(expectedOnTheDay);
        String reason = JsonPath.read(body, "$.data.matches[0].reasons[0]");
        assertThat(reason).contains(" completed on ");
    }

    @Test
    void aReadingMatchesAnyPatternOfThatReading() throws Exception {
        LocalDate tenthDayBack = jdbcTemplate.queryForObject("select min(trade_date) from (select distinct "
                + "trade_date from stock_prices order by trade_date desc limit 10) recent", LocalDate.class);
        List<String> expected = symbols("select distinct s.symbol from detected_patterns d join stocks s "
                + "on s.id = d.stock_id where d.direction = 'BULLISH' and d.detected_date >= ? order by s.symbol",
                tenthDayBack);

        String body = run(all("{\"type\": \"PATTERN\", \"direction\": \"BULLISH\", \"withinDays\": 10}"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary")
                        .value("A pattern with a bullish reading completed within the last 10 trading days"))
                .andReturn().getResponse().getContentAsString();

        assertThat(matchedSymbols(body)).isEqualTo(expected);
    }

    // --- combining ---------------------------------------------------------------------------------

    @Test
    void allOfGivesTheIntersectionAndAnyOfTheUnion() throws Exception {
        String rising = compare("EMA_20", "GREATER_THAN", "\"compareTo\": \"EMA_50\"");
        String busy = compare("VOLUME", "GREATER_THAN", "\"compareTo\": \"AVG_VOLUME_20\"");
        String gained = compare("CHANGE_PERCENT", "GREATER_THAN", "\"value\": 0");
        List<String> risingStocks = matchedSymbols(runOk(all(rising)));
        List<String> busyStocks = matchedSymbols(runOk(all(busy)));
        List<String> gainedStocks = matchedSymbols(runOk(all(gained)));

        List<String> both = matchedSymbols(runOk(all(rising, busy)));
        List<String> either = matchedSymbols(runOk(group("ANY", rising, busy)));
        // "rising and (busy or gained)"
        String nestedBody = runOk(all(rising, group("ANY", busy, gained)));

        assertThat(both).isEqualTo(risingStocks.stream().filter(busyStocks::contains).toList());
        TreeSet<String> union = new TreeSet<>(risingStocks);
        union.addAll(busyStocks);
        assertThat(either).isEqualTo(List.copyOf(union));
        assertThat(matchedSymbols(nestedBody)).isEqualTo(risingStocks.stream()
                .filter(symbol -> busyStocks.contains(symbol) || gainedStocks.contains(symbol)).toList());
        assertThat(JsonPath.<String>read(nestedBody, "$.data.summary")).isEqualTo("All of: EMA (20) is above "
                + "EMA (50); (any of: Volume is above Average volume (20); Change % is above 0)");
        assertThat(risingStocks).isNotEmpty();
        assertThat(busyStocks).isNotEmpty();
    }

    // --- missing and stale data --------------------------------------------------------------------

    @Test
    void aConditionOnAValueTheHistoryIsTooShortForMatchesNothingAndSaysWhy() throws Exception {
        // The test history is 120 days long: no stock has a 200-day average.
        run(all(compare("CLOSE", "GREATER_THAN", "\"compareTo\": \"SMA_200\"")), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocksScreened").value(33))
                .andExpect(jsonPath("$.data.stocksMatched").value(0))
                .andExpect(jsonPath("$.data.stocksMissingData").value(33))
                .andExpect(jsonPath("$.data.matches.length()").value(0))
                .andExpect(jsonPath("$.meta.totalElements").value(0));
    }

    @Test
    void aStockWithoutACandleOnTheScreenedDayIsLeftOutAndCounted() throws Exception {
        Long infyId = jdbcTemplate.queryForObject("select id from stocks where symbol = 'INFY'", Long.class);
        jdbcTemplate.update("delete from stock_prices where stock_id = ? and trade_date = ?", infyId, lastDay);
        try {
            String body = run(all(EVERY_STOCK), null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.tradeDate").value(lastDay.toString()))
                    .andExpect(jsonPath("$.data.stocksScreened").value(32))
                    .andExpect(jsonPath("$.data.stocksMatched").value(32))
                    .andExpect(jsonPath("$.data.stocksWithoutCurrentData").value(1))
                    .andReturn().getResponse().getContentAsString();
            assertThat(matchedSymbols(body)).doesNotContain("INFY");
        } finally {
            runSync(lastDay);
        }
        run(all(EVERY_STOCK), null).andExpect(jsonPath("$.data.stocksScreened").value(33));
    }

    @Test
    void inactiveStocksAreNotScreened() throws Exception {
        jdbcTemplate.update("update stocks set active = false where symbol = 'INFY'");
        try {
            String body = run(all(EVERY_STOCK), null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.stocksScreened").value(32))
                    .andExpect(jsonPath("$.data.stocksWithoutCurrentData").value(0))
                    .andReturn().getResponse().getContentAsString();
            assertThat(matchedSymbols(body)).doesNotContain("INFY");
        } finally {
            jdbcTemplate.update("update stocks set active = true where symbol = 'INFY'");
        }
    }

    // --- as of a day -------------------------------------------------------------------------------

    @Test
    void aPastDayIsScreenedWithTheDataOfThatDayOnly() throws Exception {
        // A day in the middle of the stored history, and the Sunday after it.
        LocalDate middle = jdbcTemplate.queryForObject("select trade_date from (select distinct trade_date "
                + "from stock_prices order by trade_date desc limit 1 offset 20) d", LocalDate.class);
        BigDecimal threshold = jdbcTemplate.queryForObject("select percentile_disc(0.5) within group "
                + "(order by rsi_14) from technical_indicators where trade_date = ?", BigDecimal.class, middle);
        List<String> expected = symbols("select s.symbol from technical_indicators t join stocks s "
                + "on s.id = t.stock_id where t.trade_date = ? and t.rsi_14 > ? order by s.symbol", middle, threshold);
        String screen = all(compare("RSI_14", "GREATER_THAN", "\"value\": " + threshold));

        String body = run(screen, middle).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").value(middle.toString()))
                .andExpect(jsonPath("$.data.stocksScreened").value(33))
                .andReturn().getResponse().getContentAsString();

        assertThat(expected).isNotEmpty();
        assertThat(matchedSymbols(body)).isEqualTo(expected);

        // A day without trading falls back on the latest trading day before it.
        LocalDate firstDay = jdbcTemplate.queryForObject("select min(trade_date) from stock_prices", LocalDate.class);
        LocalDate dayOff = jdbcTemplate.queryForObject("""
                select max(d)::date from generate_series(?::date, ?::date, interval '1 day') d
                where d::date not in (select trade_date from stock_prices)
                """, LocalDate.class, firstDay, lastDay);
        LocalDate tradingDayBefore = jdbcTemplate.queryForObject(
                "select max(trade_date) from stock_prices where trade_date < ?", LocalDate.class, dayOff);
        run(all(EVERY_STOCK), dayOff).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").value(tradingDayBefore.toString()));

        // Before the first stored day there is nothing to screen.
        run(all(EVERY_STOCK), firstDay.minusDays(1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tradeDate").doesNotExist())
                .andExpect(jsonPath("$.data.stocksScreened").value(0))
                .andExpect(jsonPath("$.data.stocksWithoutCurrentData").value(33))
                .andExpect(jsonPath("$.data.matches.length()").value(0));
    }

    // --- order, pages, sectors ---------------------------------------------------------------------

    @Test
    void matchesComeBySymbolUnlessAFieldIsChosenAndInPages() throws Exception {
        String bySymbol = runWith(all(EVERY_STOCK), "", "?size=100");
        List<String> symbols = matchedSymbols(bySymbol);
        assertThat(symbols).hasSize(33).isSorted();

        String first = runWith(all(EVERY_STOCK), ", \"sortBy\": \"RSI_14\", \"descending\": true", "?size=10");
        String second = runWith(all(EVERY_STOCK), ", \"sortBy\": \"RSI_14\", \"descending\": true",
                "?size=10&page=1");
        String last = runWith(all(EVERY_STOCK), ", \"sortBy\": \"RSI_14\", \"descending\": true", "?size=10&page=3");
        List<Double> ranked = new ArrayList<>(rsiValues(first));
        ranked.addAll(rsiValues(second));

        assertThat(ranked).hasSize(20).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(JsonPath.<Integer>read(first, "$.meta.totalElements")).isEqualTo(33);
        assertThat(JsonPath.<Integer>read(first, "$.meta.totalPages")).isEqualTo(4);
        assertThat(JsonPath.<Integer>read(second, "$.meta.page")).isEqualTo(1);
        assertThat(matchedSymbols(last)).hasSize(3);
        assertThat(matchedSymbols(first)).doesNotContainAnyElementsOf(matchedSymbols(second));

        String ascending = runWith(all(EVERY_STOCK), ", \"sortBy\": \"RSI_14\"", "?size=100");
        assertThat(rsiValues(ascending)).hasSize(33).isSorted();
        // The default page holds 25 stocks.
        assertThat(matchedSymbols(runOk(all(EVERY_STOCK)))).hasSize(25);
    }

    @Test
    void theScreenCanBeLimitedToSectors() throws Exception {
        String sector = jdbcTemplate.queryForObject("select sector from stocks where active group by sector "
                + "order by count(*) desc, sector limit 1", String.class);
        List<String> expected = symbols("select symbol from stocks where active and sector = ? order by symbol",
                sector);

        String body = runWith(all(EVERY_STOCK), ", \"sectors\": [\"" + sector + "\"]", "?size=100");

        assertThat(matchedSymbols(body)).isEqualTo(expected);
        assertThat(JsonPath.<Integer>read(body, "$.data.stocksScreened")).isEqualTo(expected.size());
        List<String> sectors = JsonPath.read(body, "$.data.matches[*].sector");
        assertThat(sectors).containsOnly(sector);
        String none = runWith(all(EVERY_STOCK), ", \"sectors\": [\"No such sector\"]", "");
        assertThat(JsonPath.<Integer>read(none, "$.data.stocksScreened")).isZero();
    }

    // --- rules -------------------------------------------------------------------------------------

    @Test
    void screensThatBreakARuleAreRefusedWithTheReason() throws Exception {
        run(compare("RSI_14", "LESS_THAN", "\"value\": 30"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("The outermost part of a screen must be a group."));
        run(all(compare("CLOSE", "GREATER_THAN", "\"compareTo\": \"RSI_14\"")), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message")
                        .value("Close cannot be compared with RSI (14): they measure different things."));
        run(all(compare("RSI_14", "LESS_THAN", "\"value\": 130")), null).andExpect(status().isBadRequest());
        run(all(compare("RSI_14", "LESS_THAN", "\"value\": 30, \"compareTo\": \"STOCHASTIC_K\"")), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message")
                        .value("A comparison needs either a number or a field to compare with."));
        run(all("{\"type\": \"COMPARE\", \"field\": \"RSI_14\"}"), null).andExpect(status().isBadRequest());
        run(all("{\"type\": \"PATTERN\", \"pattern\": \"DOJI\"}"), null).andExpect(status().isBadRequest());
        run(all("{\"type\": \"PATTERN\", \"pattern\": \"DOJI\", \"withinDays\": 21}"), null)
                .andExpect(status().isBadRequest());
        run("{\"type\": \"GROUP\", \"match\": \"ALL\", \"children\": []}", null).andExpect(status().isBadRequest());
        run("{\"type\": \"GROUP\", \"children\": [" + EVERY_STOCK + "]}", null).andExpect(status().isBadRequest());
        run(all(group("ANY", group("ALL", EVERY_STOCK))), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("Groups can be nested at most 2 levels deep."));
        run(all(compare("NO_SUCH_FIELD", "LESS_THAN", "\"value\": 30")), null).andExpect(status().isBadRequest());
        run(all("{\"type\": \"SOMETHING\"}"), null).andExpect(status().isBadRequest());
    }

    @Test
    void screeningFollowsTheUsualRulesOfTheApi() throws Exception {
        String body = "{\"definition\": " + all(EVERY_STOCK) + "}";
        mockMvc.perform(post("/api/v1/screens/run").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/screens/catalogue")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/screens")).andExpect(status().isUnauthorized());
        authorized(post("/api/v1/screens/run").contentType(MediaType.APPLICATION_JSON).content("{}"), userToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
        authorized(post("/api/v1/screens/run?size=500").contentType(MediaType.APPLICATION_JSON).content(body),
                userToken).andExpect(status().isBadRequest());
        authorized(post("/api/v1/screens/run").contentType(MediaType.APPLICATION_JSON)
                .content("{\"definition\": " + all(EVERY_STOCK) + ", \"exchange\": \"NYSE\"}"), userToken)
                .andExpect(status().isBadRequest());
    }

    // --- catalogue ---------------------------------------------------------------------------------

    @Test
    void theCatalogueListsTheVocabularyAndEveryExampleRuns() throws Exception {
        String body = authorized(get("/api/v1/screens/catalogue"), userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fields.length()").value(ScreenField.values().length))
                .andExpect(jsonPath("$.data.fields[0].field").value("CLOSE"))
                .andExpect(jsonPath("$.data.fields[0].label").value("Close"))
                .andExpect(jsonPath("$.data.fields[0].family").value("PRICE"))
                .andExpect(jsonPath("$.data.operators.length()").value(6))
                .andExpect(jsonPath("$.data.operators[4].operator").value("CROSSES_ABOVE"))
                .andExpect(jsonPath("$.data.operators[4].phrase").value("crossed above"))
                .andExpect(jsonPath("$.data.operators[4].cross").value(true))
                .andExpect(jsonPath("$.data.patterns.length()").value(7))
                .andExpect(jsonPath("$.data.limits.maxConditions").value(20))
                .andExpect(jsonPath("$.data.limits.maxGroupDepth").value(2))
                .andExpect(jsonPath("$.data.limits.maxPatternDays").value(20))
                .andExpect(jsonPath("$.data.limits.maxSavedScreens").value(50))
                .andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> examples = JsonPath.read(body, "$.data.examples");
        assertThat(examples).extracting(example -> example.get("name")).contains("RSI below 30", "RSI above 50",
                "EMA 20 above EMA 50", "MACD crossed above its signal line", "Volume above its 20-day average",
                "Close crossed above the 20-day high");
        for (Map<String, Object> example : examples) {
            run(jsonMapper.writeValueAsString(example.get("definition")), null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.stocksScreened").value(33))
                    .andExpect(jsonPath("$.data.stocksMissingData").value(0));
        }
    }

    // --- saved screens -----------------------------------------------------------------------------

    @Test
    void aScreenIsSavedListedChangedAndDeleted() throws Exception {
        String definition = all(compare("RSI_14", "LESS_THAN", "\"value\": 30"),
                group("ANY", compare("VOLUME", "GREATER_THAN", "\"compareTo\": \"AVG_VOLUME_20\", \"multiplier\": 1.5"),
                        "{\"type\": \"PATTERN\", \"pattern\": \"HAMMER\", \"withinDays\": 3}"));

        String created = authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("  Low RSI  ", "With volume or a hammer", definition)), userToken)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Low RSI"))
                .andExpect(jsonPath("$.data.description").value("With volume or a hammer"))
                .andExpect(jsonPath("$.data.summary").value("All of: RSI (14) is below 30; (any of: Volume is above "
                        + "1.5 × Average volume (20); Hammer completed within the last 3 trading days)"))
                .andExpect(jsonPath("$.data.definition.type").value("GROUP"))
                .andExpect(jsonPath("$.data.definition.match").value("ALL"))
                .andExpect(jsonPath("$.data.definition.children[0].field").value("RSI_14"))
                .andExpect(jsonPath("$.data.definition.children[0].value").value(30))
                // Only the properties that apply to a part are kept.
                .andExpect(jsonPath("$.data.definition.children[0].children").doesNotExist())
                .andExpect(jsonPath("$.data.definition.children[1].children[0].multiplier").value(1.5))
                .andExpect(jsonPath("$.data.definition.children[1].children[1].pattern").value("HAMMER"))
                .andExpect(jsonPath("$.data.createdAt").isString())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(created, "$.data.id");

        // What was stored runs as it is.
        Object stored = JsonPath.read(created, "$.data.definition");
        run(jsonMapper.writeValueAsString(stored), null).andExpect(status().isOk());

        authorized(get("/api/v1/screens"), userToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(id));
        authorized(get("/api/v1/screens/" + id), userToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Low RSI"));

        authorized(put("/api/v1/screens/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Rising", " ", all(compare("EMA_20", "GREATER_THAN", "\"compareTo\": \"EMA_50\"")))),
                userToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.name").value("Rising"))
                .andExpect(jsonPath("$.data.description").doesNotExist())
                .andExpect(jsonPath("$.data.summary").value("EMA (20) is above EMA (50)"));
        assertThat(jdbcTemplate.queryForObject("select updated_by from screens where id = ?", String.class, id))
                .startsWith("user:");

        authorized(delete("/api/v1/screens/" + id), userToken).andExpect(status().isOk());
        authorized(get("/api/v1/screens/" + id), userToken).andExpect(status().isNotFound());
        authorized(get("/api/v1/screens"), userToken).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void namesAreUniquePerUserWhateverTheCase() throws Exception {
        String definition = all(EVERY_STOCK);
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Breakouts", null, definition)), userToken).andExpect(status().isCreated());
        String other = authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Another", null, definition)), userToken)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer otherId = JsonPath.read(other, "$.data.id");

        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("BREAKOUTS", null, definition)), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"))
                .andExpect(jsonPath("$.error.message").value("You already have a screen named \"BREAKOUTS\"."));
        authorized(put("/api/v1/screens/" + otherId).contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("breakouts", null, definition)), userToken).andExpect(status().isConflict());
        // Keeping its own name, or changing only its case, is no conflict.
        authorized(put("/api/v1/screens/" + otherId).contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("ANOTHER", null, definition)), userToken).andExpect(status().isOk());
        // Someone else may use the same name.
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Breakouts", null, definition)), signIn()).andExpect(status().isCreated());
        authorized(get("/api/v1/screens"), userToken)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].name").value("ANOTHER"))
                .andExpect(jsonPath("$.data[1].name").value("Breakouts"));
    }

    @Test
    void aUserSeesAndChangesOnlyTheirOwnScreens() throws Exception {
        String created = authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Mine", null, all(EVERY_STOCK))), userToken)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(created, "$.data.id");
        String stranger = signIn();

        authorized(get("/api/v1/screens"), stranger).andExpect(jsonPath("$.data.length()").value(0));
        authorized(get("/api/v1/screens/" + id), stranger).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        authorized(put("/api/v1/screens/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Theirs", null, all(EVERY_STOCK))), stranger).andExpect(status().isNotFound());
        authorized(delete("/api/v1/screens/" + id), stranger).andExpect(status().isNotFound());
        authorized(get("/api/v1/screens/" + id), userToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Mine"));
    }

    @Test
    void savingChecksTheScreenAndTheNumberOfScreens() throws Exception {
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Odd", null, all(compare("CLOSE", "GREATER_THAN", "\"compareTo\": \"RSI_14\"")))),
                userToken).andExpect(status().isBadRequest());
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("  ", null, all(EVERY_STOCK))), userToken).andExpect(status().isBadRequest());
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("x".repeat(101), null, all(EVERY_STOCK))), userToken)
                .andExpect(status().isBadRequest());
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"No conditions\"}"), userToken).andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("select count(*) from screens where name in ('Odd', 'No conditions')",
                Integer.class)).isZero();

        for (int i = 1; i <= 50; i++) {
            authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                    .content(saveBody("Screen " + i, null, all(EVERY_STOCK))), userToken)
                    .andExpect(status().isCreated());
        }
        authorized(post("/api/v1/screens").contentType(MediaType.APPLICATION_JSON)
                .content(saveBody("Screen 51", null, all(EVERY_STOCK))), userToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message")
                        .value("You can save at most 50 screens. Delete one you no longer need."));
    }

    // --- helpers -----------------------------------------------------------------------------------

    private static String compare(String field, String operator, String rightSide) {
        return "{\"type\": \"COMPARE\", \"field\": \"%s\", \"operator\": \"%s\", %s}"
                .formatted(field, operator, rightSide);
    }

    private static String group(String match, String... children) {
        return "{\"type\": \"GROUP\", \"match\": \"%s\", \"children\": [%s]}"
                .formatted(match, String.join(", ", children));
    }

    private static String all(String... children) {
        return group("ALL", children);
    }

    private static String saveBody(String name, String description, String definition) {
        String describe = description == null ? "" : "\"description\": \"" + description + "\", ";
        return "{\"name\": \"" + name + "\", " + describe + "\"definition\": " + definition + "}";
    }

    /** Runs a screen, optionally as of a day, with a page large enough for every stock. */
    private ResultActions run(String definition, LocalDate asOf) throws Exception {
        String asOfProperty = asOf == null ? "" : ", \"asOf\": \"" + asOf + "\"";
        return authorized(post("/api/v1/screens/run?size=100").contentType(MediaType.APPLICATION_JSON)
                .content("{\"definition\": " + definition + asOfProperty + "}"), userToken);
    }

    private String runOk(String definition) throws Exception {
        return runWith(definition, "", "");
    }

    /** @param properties further properties of the request body, each starting with a comma */
    private String runWith(String definition, String properties, String query) throws Exception {
        return authorized(post("/api/v1/screens/run" + query).contentType(MediaType.APPLICATION_JSON)
                .content("{\"definition\": " + definition + properties + "}"), userToken)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static List<String> matchedSymbols(String body) {
        return JsonPath.read(body, "$.data.matches[*].symbol");
    }

    private static List<Double> rsiValues(String body) {
        List<Number> values = JsonPath.read(body, "$.data.matches[*].values.RSI_14");
        return values.stream().map(Number::doubleValue).toList();
    }

    private List<String> symbols(String sql, Object... arguments) {
        return jdbcTemplate.queryForList(sql, String.class, arguments);
    }

    private void runSync(LocalDate from) {
        MarketDataSyncRun run = syncService.start(SyncTrigger.MANUAL, "test", from, null);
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

    private String signIn() throws Exception {
        String email = "screen-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Screen Tester", List.of(RoleName.USER));
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private ResultActions authorized(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header("Authorization", "Bearer " + token));
    }
}
