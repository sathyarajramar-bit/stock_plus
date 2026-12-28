package com.stockpulse.common.audit;

import java.time.Clock;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware", dateTimeProviderRef = "auditDateTimeProvider")
public class JpaAuditingConfig {

    /** Auditor recorded for work that no signed-in user started (registration, migrations, scheduled jobs). */
    public static final String SYSTEM_AUDITOR = "system";

    private static final String USER_AUDITOR_PREFIX = "user:";

    /**
     * The signed-in user is recorded as {@code user:<id>}. The id is used rather than
     * the email because it never changes and is not personal data.
     */
    @Bean
    public AuditorAware<String> auditorAware() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken token) {
                return Optional.of(USER_AUDITOR_PREFIX + token.getToken().getSubject());
            }
            return Optional.of(SYSTEM_AUDITOR);
        };
    }

    @Bean
    public DateTimeProvider auditDateTimeProvider(Clock clock) {
        return () -> Optional.of(clock.instant());
    }
}
