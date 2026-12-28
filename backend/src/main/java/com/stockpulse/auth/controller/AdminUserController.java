package com.stockpulse.auth.controller;

import com.stockpulse.auth.dto.UpdateUserStatusRequest;
import com.stockpulse.auth.dto.UserResponse;
import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.auth.service.UserService;
import com.stockpulse.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Access to everything under /api/v1/admin is limited to the ADMIN role in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/users")
@Tag(name = "User administration", description = "Administrators only")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "List users, optionally filtered by email or name")
    public ApiResponse<List<UserResponse>> list(
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.page(userService.list(q, page, size));
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "Enable or disable a user")
    public ApiResponse<UserResponse> updateStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                  @Valid @RequestBody UpdateUserStatusRequest request) {
        return ApiResponse.ok(userService.setEnabled(TokenClaims.userId(jwt), id, request.enabled()));
    }
}
