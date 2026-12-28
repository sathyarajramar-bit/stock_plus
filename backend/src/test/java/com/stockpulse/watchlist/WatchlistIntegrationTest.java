package com.stockpulse.watchlist;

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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class WatchlistIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuthService authService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        requireMarketData();
        token = signUp();
    }

    @Test
    void aWatchlistIsCreatedListedRenamedAndDeleted() throws Exception {
        long id = create(token, "Banks", "Large private banks");

        mockMvc.perform(auth(get("/api/v1/watchlists"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Banks"))
                .andExpect(jsonPath("$.data[0].stockCount").value(0))
                .andExpect(jsonPath("$.data[0].containsSymbol").doesNotExist());

        mockMvc.perform(auth(put("/api/v1/watchlists/" + id), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  Private banks \",\"description\":\" \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Private banks"))
                .andExpect(jsonPath("$.data.description").doesNotExist());

        mockMvc.perform(auth(delete("/api/v1/watchlists/" + id), token)).andExpect(status().isOk());
        mockMvc.perform(auth(get("/api/v1/watchlists/" + id), token)).andExpect(status().isNotFound());
    }

    @Test
    void namesAreUniquePerUserIgnoringCase() throws Exception {
        create(token, "Momentum", null);

        mockMvc.perform(auth(post("/api/v1/watchlists"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"momentum\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
        // Another user may use the same name.
        create(signUp(), "Momentum", null);

        mockMvc.perform(auth(post("/api/v1/watchlists"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void stocksAreAddedWithTheirQuoteAndScore() throws Exception {
        long id = create(token, "Mixed", null);

        add(token, id, "reliance", "Watch the results").andExpect(status().isCreated());
        String body = add(token, id, "TCS", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.stocks.length()").value(2))
                .andExpect(jsonPath("$.data.stocks[0].symbol").value("RELIANCE"))
                .andExpect(jsonPath("$.data.stocks[0].note").value("Watch the results"))
                .andExpect(jsonPath("$.data.stocks[1].symbol").value("TCS"))
                .andExpect(jsonPath("$.data.sampleData").value(true))
                .andReturn().getResponse().getContentAsString();

        // The quote and the score are the latest stored ones.
        Map<String, Object> expected = jdbcTemplate.queryForMap("""
                select p.close_price, p.trade_date::text trade_date,
                       (select c.score from stock_scores c where c.stock_id = s.id
                        order by c.trade_date desc limit 1) score
                from stocks s join stock_prices p on p.stock_id = s.id
                where s.symbol = 'RELIANCE' order by p.trade_date desc limit 1
                """);
        assertThat(new BigDecimal(JsonPath.read(body, "$.data.stocks[0].quote.close").toString()))
                .isEqualByComparingTo((BigDecimal) expected.get("close_price"));
        assertThat(JsonPath.<String>read(body, "$.data.stocks[0].quote.tradeDate"))
                .isEqualTo(expected.get("trade_date"));
        assertThat(JsonPath.<Object>read(body, "$.data.stocks[0].quote.changePercent")).isNotNull();
        if (expected.get("score") != null) {
            assertThat(new BigDecimal(JsonPath.read(body, "$.data.stocks[0].score.score").toString()))
                    .isEqualByComparingTo((BigDecimal) expected.get("score"));
            assertThat(JsonPath.<String>read(body, "$.data.stocks[0].score.classificationLabel")).isNotBlank();
        }

        mockMvc.perform(auth(get("/api/v1/watchlists").param("symbol", "TCS"), token))
                .andExpect(jsonPath("$.data[0].stockCount").value(2))
                .andExpect(jsonPath("$.data[0].containsSymbol").value(true));
        mockMvc.perform(auth(get("/api/v1/watchlists").param("symbol", "INFY"), token))
                .andExpect(jsonPath("$.data[0].containsSymbol").value(false));
    }

    @Test
    void aStockIsOnAListOnlyOnceAndMustExist() throws Exception {
        long id = create(token, "Once", null);
        add(token, id, "INFY", null).andExpect(status().isCreated());

        add(token, id, "infy", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message", containsString("INFY is already on")));
        add(token, id, "NOSUCH", null).andExpect(status().isNotFound());
        mockMvc.perform(auth(post("/api/v1/watchlists/" + id + "/stocks"), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"symbol\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aNoteIsChangedAndAStockIsRemoved() throws Exception {
        long id = create(token, "Notes", null);
        add(token, id, "M&M", "first").andExpect(status().isCreated());

        mockMvc.perform(auth(put("/api/v1/watchlists/" + id + "/stocks/M&M"), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"second\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocks[0].note").value("second"));
        mockMvc.perform(auth(put("/api/v1/watchlists/" + id + "/stocks/M&M"), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocks[0].note").doesNotExist());

        mockMvc.perform(auth(delete("/api/v1/watchlists/" + id + "/stocks/M&M"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stocks.length()").value(0));
        mockMvc.perform(auth(delete("/api/v1/watchlists/" + id + "/stocks/M&M"), token))
                .andExpect(status().isNotFound());
    }

    @Test
    void aUserCannotSeeOrChangeAnotherUsersWatchlist() throws Exception {
        long id = create(token, "Private", null);
        add(token, id, "TCS", null).andExpect(status().isCreated());
        String other = signUp();

        mockMvc.perform(auth(get("/api/v1/watchlists"), other)).andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(auth(get("/api/v1/watchlists/" + id), other)).andExpect(status().isNotFound());
        mockMvc.perform(auth(put("/api/v1/watchlists/" + id), other).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Mine now\"}")).andExpect(status().isNotFound());
        add(other, id, "INFY", null).andExpect(status().isNotFound());
        mockMvc.perform(auth(delete("/api/v1/watchlists/" + id + "/stocks/TCS"), other))
                .andExpect(status().isNotFound());
        mockMvc.perform(auth(delete("/api/v1/watchlists/" + id), other)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/watchlists")).andExpect(status().isUnauthorized());

        mockMvc.perform(auth(get("/api/v1/watchlists/" + id), token))
                .andExpect(jsonPath("$.data.stocks.length()").value(1));
    }

    @Test
    void deletingAWatchlistRemovesItsEntries() throws Exception {
        long id = create(token, "Gone", null);
        add(token, id, "TCS", null).andExpect(status().isCreated());

        mockMvc.perform(auth(delete("/api/v1/watchlists/" + id), token)).andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject("select count(*) from watchlist_stocks where watchlist_id = ?",
                Integer.class, id)).isZero();
    }

    @Test
    void aUserCanHaveAtMostTwentyWatchlists() throws Exception {
        for (int i = 1; i <= 20; i++) {
            create(token, "List " + i, null);
        }
        mockMvc.perform(auth(post("/api/v1/watchlists"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"List 21\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message", containsString("at most 20")));
    }

    private org.springframework.test.web.servlet.ResultActions add(String as, long id, String symbol, String note)
            throws Exception {
        String content = note == null ? "{\"symbol\":\"%s\"}".formatted(symbol)
                : "{\"symbol\":\"%s\",\"note\":\"%s\"}".formatted(symbol, note);
        return mockMvc.perform(auth(post("/api/v1/watchlists/" + id + "/stocks"), as)
                .contentType(MediaType.APPLICATION_JSON).content(content));
    }

    private long create(String as, String name, String description) throws Exception {
        String content = description == null ? "{\"name\":\"%s\"}".formatted(name)
                : "{\"name\":\"%s\",\"description\":\"%s\"}".formatted(name, description);
        String body = mockMvc.perform(auth(post("/api/v1/watchlists"), as).contentType(MediaType.APPLICATION_JSON)
                        .content(content))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private String signUp() throws Exception {
        String email = "wl-" + UUID.randomUUID() + "@example.com";
        authService.createUser(email, PASSWORD, "Watchlist Tester", List.of(RoleName.USER));
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.accessToken");
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }
}
