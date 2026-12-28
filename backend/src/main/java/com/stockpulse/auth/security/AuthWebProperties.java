package com.stockpulse.auth.security;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * How the sign-in endpoints treat browsers.
 *
 * @param refreshCookieSecure   send the refresh cookie over HTTPS only; switched off only for
 *                              local development over plain HTTP
 * @param authRequestsPerMinute sign-in, registration and token requests allowed per client address
 *                              in a minute; 0 for no limit
 */
@Validated
@ConfigurationProperties("stockpulse.security.web")
public record AuthWebProperties(
        @DefaultValue("true") boolean refreshCookieSecure,
        @DefaultValue("30") @Min(0) @Max(10000) int authRequestsPerMinute) {
}
