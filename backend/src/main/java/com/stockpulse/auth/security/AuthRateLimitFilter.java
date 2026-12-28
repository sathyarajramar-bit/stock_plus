package com.stockpulse.auth.security;

import com.stockpulse.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits how often one client address may call the sign-in endpoints: a brake on guessing
 * passwords across many accounts and on mass registration. The lock of a single account after
 * failed sign-ins is separate and stays in force.
 *
 * <p>Requests are counted per address in windows of one minute. The counts are kept in this
 * process: with several instances each has its own, so the effective limit is that many times
 * higher. Behind a reverse proxy the address is the client's only when the proxy's forwarded
 * headers are trusted ({@code server.forward-headers-strategy}).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    static final String PATH_PREFIX = "/api/v1/auth/";
    private static final long WINDOW_MILLIS = 60_000;
    /** Addresses remembered within one window; beyond it the oldest counts are dropped wholesale. */
    private static final int MAX_TRACKED = 100_000;

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);

    private final int limit;
    private final SecurityErrorHandler errors;
    private final Clock clock;
    private final ConcurrentHashMap<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private volatile long window;

    public AuthRateLimitFilter(AuthWebProperties properties, SecurityErrorHandler errors, Clock clock) {
        this.limit = properties.authRequestsPerMinute();
        this.errors = errors;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return limit == 0 || !"POST".equals(request.getMethod())
                || !request.getRequestURI().startsWith(request.getContextPath() + PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = clock.millis();
        long current = now / WINDOW_MILLIS;
        if (current != window || counts.size() > MAX_TRACKED) {
            synchronized (counts) {
                if (current != window || counts.size() > MAX_TRACKED) {
                    counts.clear();
                    window = current;
                }
            }
        }
        String client = request.getRemoteAddr();
        int used = counts.computeIfAbsent(client, key -> new AtomicInteger()).incrementAndGet();
        if (used > limit) {
            if (used == limit + 1) {
                log.warn("Sign-in request limit of {} a minute reached for {}", limit, client);
            }
            long retryAfter = Math.max(1, ((current + 1) * WINDOW_MILLIS - now + 999) / 1000);
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
            errors.write(response, ErrorCode.TOO_MANY_REQUESTS,
                    "Too many attempts. Wait a minute and try again.");
            return;
        }
        chain.doFilter(request, response);
    }
}
