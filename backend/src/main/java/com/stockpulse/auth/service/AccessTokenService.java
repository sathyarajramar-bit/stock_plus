package com.stockpulse.auth.service;

import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.common.config.StockPulseProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues access tokens. A token carries the user's id, email and roles, so a
 * request is authorised from the token alone without a database lookup. The
 * price is that a token stays valid until it expires even if the user is
 * disabled meanwhile, which is why its lifetime is kept short.
 */
@Service
public class AccessTokenService {

    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final String issuer;
    private final Duration timeToLive;

    public AccessTokenService(JwtEncoder jwtEncoder, Clock clock, StockPulseProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.issuer = properties.security().jwt().issuer();
        this.timeToLive = properties.security().jwt().accessTokenTtl();
    }

    public AccessToken issue(User user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(timeToLive))
                .claim(TokenClaims.EMAIL, user.getEmail())
                .claim(TokenClaims.ROLES, user.roleNames())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, timeToLive.toSeconds());
    }

    public record AccessToken(String value, long expiresInSeconds) {
    }
}
