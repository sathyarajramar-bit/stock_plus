package com.stockpulse.support;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.config.StockPulseProperties.BootstrapAdmin;
import com.stockpulse.common.config.StockPulseProperties.Jwt;
import com.stockpulse.common.config.StockPulseProperties.Login;
import com.stockpulse.common.config.StockPulseProperties.Market;
import com.stockpulse.common.config.StockPulseProperties.MarketData;
import com.stockpulse.common.config.StockPulseProperties.Security;
import com.stockpulse.common.config.StockPulseProperties.Sync;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Shared building blocks for unit tests. */
public final class TestFixtures {

    /** Base64 of 32 bytes. Used only by tests. */
    public static final String JWT_SECRET = "c3RvY2twdWxzZS10ZXN0LXNpZ25pbmcta2V5LTMyYnl0ZXMh";

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    public static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(15);
    public static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(14);

    private TestFixtures() {
    }

    public static StockPulseProperties properties() {
        return new StockPulseProperties(
                new Market(ZoneId.of("Asia/Kolkata"), LocalTime.of(15, 30)),
                new MarketData("mock", new Sync(false, 30, 3, Duration.ZERO)),
                new Security(
                        new Jwt(JWT_SECRET, "stockpulse", ACCESS_TOKEN_TTL, REFRESH_TOKEN_TTL),
                        new Login(MAX_FAILED_ATTEMPTS, LOCK_DURATION),
                        new BootstrapAdmin(null, null)));
    }

    /** A clock that stands still until the test moves it. */
    public static final class MutableClock extends Clock {

        private Instant now;

        public MutableClock(Instant start) {
            this.now = start;
        }

        public void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
