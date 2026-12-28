package com.stockpulse.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.support.TestFixtures.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class AuthRateLimitFilterTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-05T10:00:10Z"));

    @Test
    void requestsWithinTheLimitPassAndTheNextOneIsRefused() throws Exception {
        AuthRateLimitFilter filter = filter(3);

        for (int i = 0; i < 3; i++) {
            assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse refused = call(filter, "POST", "/api/v1/auth/login", "10.0.0.1");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getContentAsString()).contains("\"success\":false").contains("TOO_MANY_REQUESTS");
        // Ten seconds of the minute have passed.
        assertThat(refused.getHeader("Retry-After")).isEqualTo("50");
    }

    @Test
    void allSignInEndpointsShareOneCount() throws Exception {
        AuthRateLimitFilter filter = filter(2);

        call(filter, "POST", "/api/v1/auth/login", "10.0.0.1");
        call(filter, "POST", "/api/v1/auth/register", "10.0.0.1");

        assertThat(call(filter, "POST", "/api/v1/auth/refresh", "10.0.0.1").getStatus()).isEqualTo(429);
    }

    @Test
    void eachAddressHasItsOwnCount() throws Exception {
        AuthRateLimitFilter filter = filter(1);
        call(filter, "POST", "/api/v1/auth/login", "10.0.0.1");

        assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void theCountStartsAgainWithTheNextMinute() throws Exception {
        AuthRateLimitFilter filter = filter(1);
        call(filter, "POST", "/api/v1/auth/login", "10.0.0.1");
        assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(429);

        clock.advance(Duration.ofSeconds(50));

        assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void otherRequestsAreNotCounted() throws Exception {
        AuthRateLimitFilter filter = filter(1);

        for (int i = 0; i < 5; i++) {
            assertThat(call(filter, "GET", "/api/v1/stocks", "10.0.0.1").getStatus()).isEqualTo(200);
            assertThat(call(filter, "POST", "/api/v1/backtests", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void aLimitOfZeroSwitchesItOff() throws Exception {
        AuthRateLimitFilter filter = filter(0);

        for (int i = 0; i < 50; i++) {
            assertThat(call(filter, "POST", "/api/v1/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        }
    }

    private AuthRateLimitFilter filter(int limit) {
        return new AuthRateLimitFilter(new AuthWebProperties(true, limit),
                new SecurityErrorHandler(JsonMapper.builder().build()), clock);
    }

    private static MockHttpServletResponse call(AuthRateLimitFilter filter, String method, String path,
                                                String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(address);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
