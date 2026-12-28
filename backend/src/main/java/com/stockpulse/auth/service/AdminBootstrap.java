package com.stockpulse.auth.service;

import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.UserRepository;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.config.StockPulseProperties.BootstrapAdmin;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator. Registration only ever creates ordinary
 * users, so without this nobody could reach the administration endpoints.
 * It runs only when an email and password are configured, and never touches
 * an account that already exists.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private static final int MIN_PASSWORD_LENGTH = 12;

    private final BootstrapAdmin settings;
    private final UserRepository userRepository;
    private final AuthService authService;

    public AdminBootstrap(StockPulseProperties properties, UserRepository userRepository, AuthService authService) {
        this.settings = properties.security().bootstrapAdmin();
        this.userRepository = userRepository;
        this.authService = authService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (settings == null || !settings.isConfigured()) {
            return;
        }
        if (userRepository.existsByEmail(User.normalizeEmail(settings.email()))) {
            return;
        }
        if (settings.password().length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "The bootstrap administrator password (ADMIN_PASSWORD) must have at least "
                            + MIN_PASSWORD_LENGTH + " characters");
        }
        User admin = authService.createUser(settings.email(), settings.password(), "Administrator",
                List.of(RoleName.USER, RoleName.ADMIN));
        log.info("Created bootstrap administrator with id {}", admin.getId());
    }
}
