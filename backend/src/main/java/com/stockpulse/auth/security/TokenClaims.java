package com.stockpulse.auth.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** Names of the custom claims in an access token, and how to read the user from one. */
public final class TokenClaims {

    public static final String EMAIL = "email";
    public static final String ROLES = "roles";

    private TokenClaims() {
    }

    /** The subject of an access token is the user's id. */
    public static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
