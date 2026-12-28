package com.stockpulse.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stockpulse.auth.dto.AuthResponse;
import com.stockpulse.auth.dto.LoginRequest;
import com.stockpulse.auth.dto.RegisterRequest;
import com.stockpulse.auth.entity.RoleName;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.RoleRepository;
import com.stockpulse.auth.repository.UserRepository;
import com.stockpulse.auth.service.AccessTokenService.AccessToken;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.support.TestFixtures;
import com.stockpulse.support.TestFixtures.MutableClock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    private static final Instant START = Instant.parse("2026-01-05T04:00:00Z");
    private static final String EMAIL = "asha@example.com";
    private static final String PASSWORD = "correct-horse-1";

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AccessTokenService accessTokenService;
    @Mock
    private RefreshTokenService refreshTokenService;

    private final MutableClock clock = new MutableClock(START);
    private final User user = new User(EMAIL, "stored-hash", "Asha Rao", List.of());
    private AuthService service;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(passwordEncoder.matches(PASSWORD, "stored-hash")).thenReturn(true);
        when(accessTokenService.issue(any())).thenReturn(new AccessToken("access-jwt", 900));
        when(refreshTokenService.issue(any())).thenReturn("refresh-token");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        service = new AuthService(userRepository, roleRepository, passwordEncoder, accessTokenService,
                refreshTokenService, clock, TestFixtures.properties());
    }

    @Test
    void loginWithCorrectPasswordReturnsBothTokensAndTheUser() {
        AuthResponse response = service.login(new LoginRequest(EMAIL, PASSWORD));

        assertThat(response.accessToken()).isEqualTo("access-jwt");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900);
        assertThat(response.user().email()).isEqualTo(EMAIL);
        assertThat(user.getLastLoginAt()).isEqualTo(START);
    }

    @Test
    void emailIsMatchedWithoutRegardToCaseOrSurroundingSpaces() {
        assertThat(service.login(new LoginRequest("  ASHA@Example.com ", PASSWORD)).user().email()).isEqualTo(EMAIL);
    }

    @Test
    void wrongPasswordIsRejectedAndCounted() {
        assertInvalidCredentials(new LoginRequest(EMAIL, "wrong"));

        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void unknownEmailGetsTheSameErrorAsAWrongPasswordAndStillComparesAHash() {
        assertInvalidCredentials(new LoginRequest("nobody@example.com", PASSWORD));

        verify(passwordEncoder).matches(PASSWORD, "encoded");
    }

    @Test
    void accountLocksAfterTheConfiguredNumberOfFailuresEvenForTheRightPassword() {
        for (int i = 0; i < TestFixtures.MAX_FAILED_ATTEMPTS; i++) {
            assertInvalidCredentials(new LoginRequest(EMAIL, "wrong"));
        }

        assertError(new LoginRequest(EMAIL, PASSWORD), ErrorCode.ACCOUNT_LOCKED);
    }

    @Test
    void lockedAccountCanSignInAgainOnceTheLockHasExpired() {
        for (int i = 0; i < TestFixtures.MAX_FAILED_ATTEMPTS; i++) {
            assertInvalidCredentials(new LoginRequest(EMAIL, "wrong"));
        }
        clock.advance(TestFixtures.LOCK_DURATION);

        assertThat(service.login(new LoginRequest(EMAIL, PASSWORD)).accessToken()).isEqualTo("access-jwt");
    }

    @Test
    void disabledAccountIsReportedOnlyWhenThePasswordIsRight() {
        user.setEnabled(false);

        assertError(new LoginRequest(EMAIL, PASSWORD), ErrorCode.ACCOUNT_DISABLED);
        assertInvalidCredentials(new LoginRequest(EMAIL, "wrong"));
    }

    @Test
    void registerCreatesAUserWithTheUserRoleAndSignsIn() {
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

        AuthResponse response = service.register(new RegisterRequest(" New@Example.com", PASSWORD, "New User"));

        assertThat(response.user().email()).isEqualTo("new@example.com");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        verify(roleRepository).findByNameIn(List.of(RoleName.USER));
        verify(passwordEncoder).encode(PASSWORD);
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyRegistered() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest(EMAIL, PASSWORD, "Asha Rao")))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerReportsAConflictWhenTwoRegistrationsRace() {
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("uq_users_email"));

        assertThatThrownBy(() -> service.register(new RegisterRequest("new@example.com", PASSWORD, "New User")))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
    }

    private void assertInvalidCredentials(LoginRequest request) {
        assertError(request, ErrorCode.INVALID_CREDENTIALS);
    }

    private void assertError(LoginRequest request, ErrorCode expected) {
        assertThatThrownBy(() -> service.login(request))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(expected);
                    if (expected == ErrorCode.INVALID_CREDENTIALS) {
                        assertThat(ex.getMessage()).isEqualTo("Invalid email or password.");
                    }
                });
    }
}
