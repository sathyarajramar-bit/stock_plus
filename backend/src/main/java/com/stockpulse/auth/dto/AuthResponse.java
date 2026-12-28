package com.stockpulse.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AuthResponse(
        @Schema(description = "JWT to send as 'Authorization: Bearer <token>'") String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Seconds until the access token expires", example = "900") long expiresIn,
        @Schema(description = "Single-use token that obtains the next access token; replaced on every use. "
                + "Absent when the client asked for it as a cookie.")
        String refreshToken,
        UserResponse user) {

    public static final String BEARER = "Bearer";

    /** For a client that receives its refresh token as a cookie. */
    public AuthResponse withoutRefreshToken() {
        return new AuthResponse(accessToken, tokenType, expiresIn, null, user);
    }
}
