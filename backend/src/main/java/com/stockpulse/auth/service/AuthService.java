package com.stockpulse.auth.service;

import com.stockpulse.auth.dto.AuthResponse;
import com.stockpulse.auth.dto.LoginRequest;
import com.stockpulse.auth.dto.RegisterRequest;
import com.stockpulse.auth.dto.UserResponse;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.RoleRepository;
import com.stockpulse.auth.repository.UserRepository;
import com.stockpulse.auth.service.AccessTokenService.AccessToken;
import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;
    private final Clock clock;
    private final StockPulseProperties.Login loginPolicy;

    /** Compared against when the email is unknown, so that case takes as long as a wrong password. */
    private final String decoyPasswordHash;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                       AccessTokenService accessTokenService, RefreshTokenService refreshTokenService, Clock clock,
                       StockPulseProperties properties) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.clock = clock;
        this.loginPolicy = properties.security().login();
        this.decoyPasswordHash = passwordEncoder.encode("decoy-password-never-matches");
    }

    /** Creates the account with the USER role and signs the new user in. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        User user = createUser(request.email(), request.password(), request.fullName(), List.of(RoleName.USER));
        user.recordSuccessfulLogin(clock.instant());
        log.info("Registered user {}", user.getId());
        return startSession(user);
    }

    /**
     * Shared by registration and the administrator bootstrap.
     *
     * @throws BusinessException CONFLICT when the email is already registered
     */
    @Transactional
    public User createUser(String email, String rawPassword, String fullName, List<RoleName> roleNames) {
        String normalizedEmail = User.normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw emailTaken();
        }
        User user = new User(normalizedEmail, passwordEncoder.encode(rawPassword), fullName,
                roleRepository.findByNameIn(roleNames));
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two registrations of the same email at the same moment: the unique constraint decides.
            throw emailTaken();
        }
    }

    /**
     * The failure counter must be saved even though the method ends with an exception,
     * hence no rollback for business exceptions.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public AuthResponse login(LoginRequest request) {
        Instant now = clock.instant();
        User user = userRepository.findByEmail(User.normalizeEmail(request.email())).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), decoyPasswordHash);
            throw invalidCredentials();
        }
        if (user.isLocked(now)) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED,
                    "Too many failed sign-in attempts. Please try again later.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now, loginPolicy.maxFailedAttempts(), loginPolicy.lockDuration());
            if (user.isLocked(now)) {
                log.warn("User {} locked until {} after repeated failed sign-ins", user.getId(), user.getLockedUntil());
            }
            throw invalidCredentials();
        }
        // Checked only after the password, so that the state of an account is not revealed to strangers.
        if (!user.isEnabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, "This account has been disabled.");
        }
        user.recordSuccessfulLogin(now);
        return startSession(user);
    }

    /** Exchanges a refresh token for a new access token and a new refresh token. */
    @Transactional(noRollbackFor = BusinessException.class)
    public AuthResponse refresh(String refreshToken) {
        return startSession(refreshTokenService.consume(refreshToken));
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    private AuthResponse startSession(User user) {
        AccessToken accessToken = accessTokenService.issue(user);
        String refreshToken = refreshTokenService.issue(user);
        return new AuthResponse(accessToken.value(), AuthResponse.BEARER, accessToken.expiresInSeconds(),
                refreshToken, UserResponse.from(user));
    }

    /** One message for an unknown email and a wrong password: it must not reveal which emails exist. */
    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
    }

    private static BusinessException emailTaken() {
        return new BusinessException(ErrorCode.CONFLICT, "An account with this email already exists.");
    }
}
