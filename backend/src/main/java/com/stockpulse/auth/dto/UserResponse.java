package com.stockpulse.auth.dto;

import com.stockpulse.auth.entity.User;
import java.time.Instant;
import java.util.List;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        List<String> roles,
        boolean enabled,
        Instant createdAt,
        Instant lastLoginAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.roleNames(),
                user.isEnabled(),
                user.getCreatedAt(),
                user.getLastLoginAt());
    }
}
