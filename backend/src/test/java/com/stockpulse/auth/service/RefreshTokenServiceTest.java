package com.stockpulse.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stockpulse.auth.entity.RefreshToken;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.RefreshTokenRepository;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.support.TestFixtures;
import com.stockpulse.support.TestFixtures.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant START = Instant.parse("2026-01-05T04:00:00Z");

    @Mock
    private RefreshTokenRepository repository;

    private final MutableClock clock = new MutableClock(START);
    private final User user = new User("asha@example.com", "hash", "Asha Rao", List.of());
    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, clock, TestFixtures.properties());
    }

    @Test
    void issuedTokenIsStoredOnlyAsAHashAndExpiresAfterItsLifetime() {
        String token = service.issue(user);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(token).hasSizeGreaterThanOrEqualTo(43);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(START.plus(TestFixtures.REFRESH_TOKEN_TTL));
        when(repository.findByTokenHash(RefreshTokenService.hash(token))).thenReturn(Optional.of(saved.getValue()));
        assertThat(service.consume(token)).isSameAs(user);
    }

    @Test
    void everyIssuedTokenIsDifferent() {
        assertThat(service.issue(user)).isNotEqualTo(service.issue(user));
    }

    @Test
    void aTokenCanBeUsedOnlyOnce() {
        RefreshToken stored = stored("token-1", START.plus(Duration.ofDays(1)));

        service.consume("token-1");

        assertThat(stored.isRevoked()).isTrue();
        assertThatThrownBy(() -> service.consume("token-1")).satisfies(RefreshTokenServiceTest::isTokenInvalid);
    }

    @Test
    void reuseLongAfterRotationEndsAllSessionsOfTheUser() {
        stored("token-1", START.plus(Duration.ofDays(1)));
        service.consume("token-1");
        clock.advance(RefreshTokenService.ROTATION_GRACE.plusSeconds(1));

        assertThatThrownBy(() -> service.consume("token-1")).satisfies(RefreshTokenServiceTest::isTokenInvalid);

        verify(repository).revokeAllForUser(user.getId(), clock.instant());
    }

    @Test
    void reuseWithinTheGracePeriodIsRejectedButEndsNoOtherSession() {
        stored("token-1", START.plus(Duration.ofDays(1)));
        service.consume("token-1");
        clock.advance(RefreshTokenService.ROTATION_GRACE.minusSeconds(1));

        assertThatThrownBy(() -> service.consume("token-1")).satisfies(RefreshTokenServiceTest::isTokenInvalid);

        verify(repository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void expiredTokenIsRejected() {
        RefreshToken stored = stored("token-1", START.plus(Duration.ofHours(1)));
        clock.advance(Duration.ofHours(1));

        assertThatThrownBy(() -> service.consume("token-1")).satisfies(RefreshTokenServiceTest::isTokenInvalid);
        assertThat(stored.isRevoked()).isFalse();
    }

    @Test
    void unknownTokenIsRejected() {
        when(repository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consume("never-issued")).satisfies(RefreshTokenServiceTest::isTokenInvalid);
    }

    @Test
    void tokenOfADisabledUserIsRejected() {
        stored("token-1", START.plus(Duration.ofDays(1)));
        user.setEnabled(false);

        assertThatThrownBy(() -> service.consume("token-1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_DISABLED));
    }

    @Test
    void revokingAnUnknownTokenDoesNothing() {
        when(repository.findByTokenHash(any())).thenReturn(Optional.empty());

        service.revoke("never-issued");
    }

    private RefreshToken stored(String token, Instant expiresAt) {
        RefreshToken stored = new RefreshToken(user, RefreshTokenService.hash(token), expiresAt);
        when(repository.findByTokenHash(RefreshTokenService.hash(token))).thenReturn(Optional.of(stored));
        return stored;
    }

    private static void isTokenInvalid(Throwable thrown) {
        assertThat(thrown).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOKEN_INVALID));
    }
}
