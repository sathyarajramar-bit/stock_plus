package com.stockpulse.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /**
     * The one source of "now". Code takes this bean instead of calling
     * {@code Instant.now()} so that time-dependent logic (trading dates,
     * schedules, token expiry) can be tested with a fixed clock.
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
