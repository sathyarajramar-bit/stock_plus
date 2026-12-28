package com.stockpulse.common.cache;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param store        where cached values are kept
 * @param dashboardTtl how long a calculated dashboard is served at most; zero switches its cache off
 */
@Validated
@ConfigurationProperties("stockpulse.cache")
public record CacheProperties(
        @DefaultValue("memory") @NotNull Store store,
        @DefaultValue("60s") @NotNull Duration dashboardTtl) {

    public enum Store {
        /** In this process. Right for one instance. */
        MEMORY,
        /** In Redis, shared by all instances, so that a value dropped by one is dropped for all. */
        REDIS
    }
}
