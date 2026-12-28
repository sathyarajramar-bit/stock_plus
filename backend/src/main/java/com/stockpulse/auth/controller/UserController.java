package com.stockpulse.auth.controller;

import com.stockpulse.auth.dto.ChangePasswordRequest;
import com.stockpulse.auth.dto.UpdateProfileRequest;
import com.stockpulse.auth.dto.UserResponse;
import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.auth.service.UserService;
import com.stockpulse.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "Profile", description = "The signed-in user's own account")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "The signed-in user's profile")
    public ApiResponse<UserResponse> profile(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(userService.getProfile(TokenClaims.userId(jwt)));
    }

    @PutMapping
    @Operation(summary = "Update the signed-in user's profile")
    public ApiResponse<UserResponse> updateProfile(@AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok(userService.updateProfile(TokenClaims.userId(jwt), request));
    }

    @PutMapping("/password")
    @Operation(summary = "Change the password; ends all of the user's sessions")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(TokenClaims.userId(jwt), request);
        return ApiResponse.ok(null);
    }
}
