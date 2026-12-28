package com.stockpulse.auth.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-01-05T04:00:00Z");
    private static final int MAX_ATTEMPTS = 5;
    private static final Duration LOCK = Duration.ofMinutes(15);

    private final User user = new User("  Asha@Example.COM ", "hash", "  Asha Rao ", List.of());

    @Test
    void emailIsStoredTrimmedAndLowerCase() {
        assertThat(user.getEmail()).isEqualTo("asha@example.com");
        assertThat(user.getFullName()).isEqualTo("Asha Rao");
    }

    @Test
    void staysUnlockedBelowTheFailureLimit() {
        failTimes(MAX_ATTEMPTS - 1);

        assertThat(user.isLocked(NOW)).isFalse();
        assertThat(user.getFailedLoginAttempts()).isEqualTo(MAX_ATTEMPTS - 1);
    }

    @Test
    void locksOnReachingTheFailureLimit() {
        failTimes(MAX_ATTEMPTS);

        assertThat(user.isLocked(NOW)).isTrue();
        assertThat(user.getLockedUntil()).isEqualTo(NOW.plus(LOCK));
    }

    @Test
    void lockEndsExactlyWhenItsDurationHasPassed() {
        failTimes(MAX_ATTEMPTS);

        assertThat(user.isLocked(NOW.plus(LOCK).minusSeconds(1))).isTrue();
        assertThat(user.isLocked(NOW.plus(LOCK))).isFalse();
    }

    @Test
    void aNewLockNeedsAFullRunOfFailures() {
        failTimes(MAX_ATTEMPTS);
        Instant afterLock = NOW.plus(LOCK);

        user.recordFailedLogin(afterLock, MAX_ATTEMPTS, LOCK);

        assertThat(user.isLocked(afterLock)).isFalse();
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void successfulLoginClearsFailuresAndRecordsTheTime() {
        failTimes(MAX_ATTEMPTS - 1);

        user.recordSuccessfulLogin(NOW);

        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
        failTimes(MAX_ATTEMPTS - 1);
        assertThat(user.isLocked(NOW)).isFalse();
    }

    private void failTimes(int times) {
        for (int i = 0; i < times; i++) {
            user.recordFailedLogin(NOW, MAX_ATTEMPTS, LOCK);
        }
    }
}
