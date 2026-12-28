package com.stockpulse.auth.service;

import com.stockpulse.auth.dto.ChangePasswordRequest;
import com.stockpulse.auth.dto.UpdateProfileRequest;
import com.stockpulse.auth.dto.UserResponse;
import com.stockpulse.auth.entity.User;
import com.stockpulse.auth.repository.UserRepository;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, RefreshTokenService refreshTokenService,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return UserResponse.from(find(userId));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = find(userId);
        user.rename(request.fullName());
        return UserResponse.from(user);
    }

    /**
     * Changes the password and ends every session of the user, so that anyone who
     * was signed in with the old password, on any device, has to sign in again.
     */
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = find(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "The current password is not correct.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.CONFLICT, "The new password must differ from the current one.");
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        userRepository.saveAndFlush(user);
        refreshTokenService.revokeAllForUser(userId);
        log.info("User {} changed their password", userId);
    }

    /** For administrators. Users are listed by email; {@code query} filters on email and name. */
    @Transactional(readOnly = true)
    public Page<UserResponse> list(String query, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("email"));
        Page<User> users = query == null || query.isBlank()
                ? userRepository.findAll(pageable)
                : userRepository.search(containsPattern(query), pageable);
        return users.map(UserResponse::from);
    }

    /**
     * For administrators. Disabling ends the user's sessions; an access token already
     * issued keeps working until it expires (minutes), as it is not looked up per request.
     */
    @Transactional
    public UserResponse setEnabled(Long actingUserId, Long userId, boolean enabled) {
        if (!enabled && actingUserId.equals(userId)) {
            throw new BusinessException(ErrorCode.CONFLICT, "You cannot disable your own account.");
        }
        User user = find(userId);
        user.setEnabled(enabled);
        userRepository.saveAndFlush(user);
        if (!enabled) {
            refreshTokenService.revokeAllForUser(userId);
        }
        log.info("User {} was {} by user {}", userId, enabled ? "enabled" : "disabled", actingUserId);
        return UserResponse.from(user);
    }

    private User find(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    /** Builds a LIKE pattern in which the user's text is matched literally. */
    private static String containsPattern(String query) {
        String escaped = query.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
