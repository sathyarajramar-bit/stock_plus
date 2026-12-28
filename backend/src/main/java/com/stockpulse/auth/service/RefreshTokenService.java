package com.stockpulse.auth.service;

import com.stockpulse.auth.entity.RefreshToken;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.RefreshTokenRepository;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh tokens keep a user signed in beyond the short life of an access token.
 *
 * <p>A refresh token is a random value, usable once: every use replaces it with
 * a new one ("rotation"). If a token that was already used turns up again, two
 * parties hold the same token, so one of them stole it; every session of that
 * user is then ended and both must sign in again.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private static final int TOKEN_BYTES = 32;

    /**
     * Two requests of the same client can race (two browser tabs refreshing at once).
     * A token replaced this recently is rejected without being treated as theft.
     */
    static final Duration ROTATION_GRACE = Duration.ofSeconds(30);

    private static final String INVALID_MESSAGE = "Your session has expired or is not valid. Please sign in again.";

    private final RefreshTokenRepository repository;
    private final Clock clock;
    private final Duration timeToLive;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, Clock clock, StockPulseProperties properties) {
        this.repository = repository;
        this.clock = clock;
        this.timeToLive = properties.security().jwt().refreshTokenTtl();
    }

    /** Starts a session and returns its token. This is the only moment the token is available. */
    @Transactional
    public String issue(User user) {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.save(new RefreshToken(user, hash(token), clock.instant().plus(timeToLive)));
        return token;
    }

    /**
     * Uses up a token and returns the user it belongs to. The caller issues the replacement.
     * Ending all sessions on re-use must survive the exception, hence no rollback for it.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public User consume(String token) {
        Instant now = clock.instant();
        RefreshToken stored = repository.findByTokenHash(hash(token)).orElseThrow(RefreshTokenService::invalid);
        User user = stored.getUser();

        if (stored.isRevoked()) {
            if (stored.getRevokedAt().plus(ROTATION_GRACE).isBefore(now)) {
                int ended = repository.revokeAllForUser(user.getId(), now);
                log.warn("Refresh token re-use detected for user {}: ended {} session(s)", user.getId(), ended);
            }
            throw invalid();
        }
        if (stored.isExpired(now)) {
            throw invalid();
        }
        if (!user.isEnabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, "This account has been disabled.");
        }
        stored.revoke(now);
        return user;
    }

    /** Ends one session. Unknown and already ended tokens are ignored, so sign-out always succeeds. */
    @Transactional
    public void revoke(String token) {
        repository.findByTokenHash(hash(token)).ifPresent(stored -> stored.revoke(clock.instant()));
    }

    @Transactional
    public int revokeAllForUser(Long userId) {
        return repository.revokeAllForUser(userId, clock.instant());
    }

    /** Expired tokens are useless; removing them nightly keeps the table small. */
    @Scheduled(cron = "0 30 3 * * *", zone = "${stockpulse.market.zone}")
    @Transactional
    public void purgeExpired() {
        int removed = repository.deleteExpiredBefore(clock.instant());
        log.info("Removed {} expired refresh token(s)", removed);
    }

    static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.TOKEN_INVALID, INVALID_MESSAGE);
    }
}
