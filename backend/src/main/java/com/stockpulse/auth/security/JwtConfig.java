package com.stockpulse.auth.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.stockpulse.common.config.StockPulseProperties;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Access tokens are JWTs signed with HMAC-SHA256. One symmetric key is enough
 * because the application that issues the tokens is the only one that verifies them.
 */
@Configuration
public class JwtConfig {

    private static final int MIN_KEY_BYTES = 32;

    @Bean
    SecretKey jwtSigningKey(StockPulseProperties properties) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(properties.security().jwt().secret().strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("stockpulse.security.jwt.secret (JWT_SECRET) must be Base64 encoded", e);
        }
        if (key.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "stockpulse.security.jwt.secret (JWT_SECRET) must decode to at least " + MIN_KEY_BYTES + " bytes");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    /** Rejects a token whose signature, expiry or issuer is wrong. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, StockPulseProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.security().jwt().issuer()));
        return decoder;
    }
}
