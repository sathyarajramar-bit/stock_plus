package com.stockpulse.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Application settings under the {@code stockpulse} prefix. Validated at start-up
 * so a bad configuration stops the application instead of failing later.
 */
@Validated
@ConfigurationProperties(prefix = "stockpulse")
public record StockPulseProperties(
        @NotNull @Valid Market market,
        @NotNull @Valid MarketData marketData,
        @NotNull @Valid Security security) {

    /** Provider name that serves generated sample data instead of real market data. */
    public static final String MOCK_PROVIDER = "mock";

    /**
     * @param zone      exchange time zone; trading dates and schedules are evaluated in it
     * @param closeTime end of the trading session; a day's candle is final only after it
     */
    public record Market(@NotNull ZoneId zone, @NotNull LocalTime closeTime) {
    }

    public record MarketData(@NotBlank String provider, @NotNull @Valid Sync sync) {

        public boolean isSampleData() {
            return MOCK_PROVIDER.equalsIgnoreCase(provider);
        }
    }

    /**
     * @param onStartup          run a sync when the application starts
     * @param initialHistoryDays how far back to load prices for a stock that has none yet
     * @param maxAttempts        tries per stock before its sync is given up
     * @param retryBackoff       wait before the second try; grows with each further try
     */
    public record Sync(
            boolean onStartup,
            @Min(1) @Max(3660) int initialHistoryDays,
            @Min(1) @Max(10) int maxAttempts,
            @NotNull Duration retryBackoff) {
    }

    public record Security(@NotNull @Valid Jwt jwt, @NotNull @Valid Login login, BootstrapAdmin bootstrapAdmin) {
    }

    /**
     * @param secret          Base64 of the HMAC signing key, at least 32 bytes
     * @param accessTokenTtl  lifetime of an access token; short, as it cannot be revoked
     * @param refreshTokenTtl lifetime of a refresh token, i.e. how long a session lasts unused
     */
    public record Jwt(
            @NotBlank(message = "must be set (environment variable JWT_SECRET)") String secret,
            @NotBlank String issuer,
            @NotNull Duration accessTokenTtl,
            @NotNull Duration refreshTokenTtl) {
    }

    /**
     * @param maxFailedAttempts consecutive wrong passwords after which the account is locked
     * @param lockDuration      how long the lock lasts
     */
    public record Login(@Min(1) int maxFailedAttempts, @NotNull Duration lockDuration) {
    }

    public record BootstrapAdmin(String email, String password) {

        public boolean isConfigured() {
            return email != null && !email.isBlank() && password != null && !password.isBlank();
        }
    }
}
