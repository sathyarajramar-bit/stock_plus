package com.stockpulse.auth.security;

import com.stockpulse.common.config.StockPulseProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The refresh token as a cookie, for clients that are web pages.
 *
 * <p>A page cannot keep a long-lived credential safely: whatever script runs in it can read its
 * storage. The cookie is HttpOnly, so no script can read it; it is sent only to the sign-in
 * endpoints (its path), only over HTTPS, and never with a request that another site started
 * (SameSite=Strict). A client that asks for this transport never sees its refresh token.
 *
 * <p>Other clients (a mobile app, a script) keep receiving the token in the response body.
 */
@Component
public class RefreshTokenCookie {

    public static final String NAME = "sp_refresh";
    /** A client sends this header with the value {@link #COOKIE} to use the cookie. */
    public static final String TRANSPORT_HEADER = "X-Refresh-Token-Transport";
    public static final String COOKIE = "cookie";

    private static final String PATH = "/api/v1/auth";

    private final boolean secure;
    private final Duration lifetime;

    public RefreshTokenCookie(AuthWebProperties web, StockPulseProperties properties) {
        this.secure = web.refreshCookieSecure();
        this.lifetime = properties.security().jwt().refreshTokenTtl();
    }

    /**
     * Whether the request asks for the cookie. Only a script of our own origin can add a header
     * to a request, so the header also shows that the request was not started by another site.
     */
    public boolean requestedBy(HttpServletRequest request) {
        return COOKIE.equalsIgnoreCase(request.getHeader(TRANSPORT_HEADER));
    }

    /** The token the request carries as a cookie, or null. */
    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public String holding(String refreshToken) {
        return build(refreshToken, lifetime);
    }

    /** Removes the cookie from the browser. */
    public String cleared() {
        return build("", Duration.ZERO);
    }

    private String build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build()
                .toString();
    }
}
