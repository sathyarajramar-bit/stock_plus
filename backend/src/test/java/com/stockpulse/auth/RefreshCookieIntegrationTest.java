package com.stockpulse.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.stockpulse.support.AbstractIntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The refresh token as an HttpOnly cookie, for clients that are web pages. */
class RefreshCookieIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Tr4ding-desk";
    private static final String COOKIE = "sp_refresh";
    private static final String TRANSPORT = "X-Refresh-Token-Transport";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void aWebClientGetsItsRefreshTokenAsACookieAndNeverInTheBody() throws Exception {
        ResultActions registered = register(true).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());

        String cookie = registered.andReturn().getResponse().getHeader("Set-Cookie");
        assertThat(cookie).startsWith(COOKIE + "=").contains("HttpOnly").contains("Secure")
                .contains("SameSite=Strict").contains("Path=/api/v1/auth").contains("Max-Age=1209600");
        assertThat(cookieValue(registered)).isNotBlank();
    }

    @Test
    void theCookieIsExchangedForANewOneAndTheOldOneStopsWorking() throws Exception {
        String first = cookieValue(register(true));

        ResultActions refreshed = refresh(first, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());
        String second = cookieValue(refreshed);

        assertThat(second).isNotBlank().isNotEqualTo(first);
        // A failed exchange does not touch the cookie: another tab may just have replaced it.
        refresh(first, true).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_INVALID"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void theCookieCountsOnlyWithTheHeaderThatAnotherSiteCannotSend() throws Exception {
        String cookie = cookieValue(register(true));

        refresh(cookie, false).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_INVALID"));
        // The token was not used up by the refused request.
        refresh(cookie, true).andExpect(status().isOk());
    }

    @Test
    void withoutAnyTokenTheExchangeIsRefused() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_INVALID"));
        mockMvc.perform(post("/api/v1/auth/refresh").header(TRANSPORT, "cookie"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void signingOutEndsTheSessionAndRemovesTheCookie() throws Exception {
        String cookie = cookieValue(register(true));

        ResultActions signedOut = mockMvc.perform(post("/api/v1/auth/logout").header(TRANSPORT, "cookie")
                .cookie(new Cookie(COOKIE, cookie))).andExpect(status().isOk());

        assertThat(signedOut.andReturn().getResponse().getHeader("Set-Cookie"))
                .startsWith(COOKIE + "=;").contains("Max-Age=0").contains("Path=/api/v1/auth");
        refresh(cookie, true).andExpect(status().isUnauthorized());
        // Signing out without a session is not an error.
        mockMvc.perform(post("/api/v1/auth/logout").header(TRANSPORT, "cookie")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isOk());
    }

    @Test
    void otherClientsKeepGettingTheTokenInTheBodyAndNoCookie() throws Exception {
        ResultActions registered = register(false).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(header().doesNotExist("Set-Cookie"));
        String token = JsonPath.read(registered.andReturn().getResponse().getContentAsString(),
                "$.data.refreshToken");

        mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void signingInWithTheHeaderAlsoSetsTheCookie() throws Exception {
        String email = "cookie-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","fullName":"Cookie Tester"}""".formatted(email, PASSWORD)))
                .andExpect(status().isCreated());

        ResultActions signedIn = mockMvc.perform(post("/api/v1/auth/login").header(TRANSPORT, "cookie")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist());

        refresh(cookieValue(signedIn), true).andExpect(status().isOk());
    }

    private ResultActions register(boolean byCookie) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"cookie-%s@example.com","password":"%s","fullName":"Cookie Tester"}"""
                        .formatted(UUID.randomUUID(), PASSWORD));
        return mockMvc.perform(byCookie ? request.header(TRANSPORT, "cookie") : request);
    }

    private ResultActions refresh(String cookie, boolean withHeader) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, cookie));
        return mockMvc.perform(withHeader ? request.header(TRANSPORT, "cookie") : request);
    }

    private static String cookieValue(ResultActions result) {
        String header = result.andReturn().getResponse().getHeader("Set-Cookie");
        assertThat(header).as("Set-Cookie").isNotNull();
        return header.substring(header.indexOf('=') + 1, header.indexOf(';'));
    }
}
