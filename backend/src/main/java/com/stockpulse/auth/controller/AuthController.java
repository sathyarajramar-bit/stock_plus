package com.stockpulse.auth.controller;

import com.stockpulse.auth.dto.AuthResponse;
import com.stockpulse.auth.dto.LoginRequest;
import com.stockpulse.auth.dto.RefreshTokenRequest;
import com.stockpulse.auth.dto.RegisterRequest;
import com.stockpulse.auth.security.RefreshTokenCookie;
import com.stockpulse.auth.service.AuthService;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The refresh token travels in one of two ways, chosen by the client. By default it is in the
 * request and response bodies. A web page sends the header
 * {@code X-Refresh-Token-Transport: cookie} instead and gets it as an HttpOnly cookie, never in
 * a body (see {@link RefreshTokenCookie}).
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Registration, sign-in and session tokens")
@SecurityRequirements // none: these endpoints are called without an access token
public class AuthController {

    private static final String TRANSPORT = "Send 'cookie' to receive the refresh token as an HttpOnly cookie "
            + "and not in the body. For web pages.";

    private final AuthService authService;
    private final RefreshTokenCookie cookie;

    public AuthController(AuthService authService, RefreshTokenCookie cookie) {
        this.authService = authService;
        this.cookie = cookie;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account and sign in")
    @Parameter(name = RefreshTokenCookie.TRANSPORT_HEADER, in = ParameterIn.HEADER, description = TRANSPORT)
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                              HttpServletRequest http, HttpServletResponse response) {
        return ApiResponse.ok(deliver(authService.register(request), cookie.requestedBy(http), response));
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with email and password")
    @Parameter(name = RefreshTokenCookie.TRANSPORT_HEADER, in = ParameterIn.HEADER, description = TRANSPORT)
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                           HttpServletRequest http, HttpServletResponse response) {
        return ApiResponse.ok(deliver(authService.login(request), cookie.requestedBy(http), response));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange a refresh token for a new access token and a new refresh token",
            description = "The token is taken from the body, or from the cookie when the transport header "
                    + "says so. The new one comes back the same way.")
    @Parameter(name = RefreshTokenCookie.TRANSPORT_HEADER, in = ParameterIn.HEADER, description = TRANSPORT)
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody(required = false) RefreshTokenRequest request,
                                             HttpServletRequest http, HttpServletResponse response) {
        boolean byCookie = cookie.requestedBy(http);
        String token = token(request, byCookie, http);
        if (token == null) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Please sign in again.");
        }
        // A failed exchange leaves the cookie alone: another tab may just have replaced it.
        return ApiResponse.ok(deliver(authService.refresh(token), byCookie, response));
    }

    @PostMapping("/logout")
    @Operation(summary = "Sign out: ends the session the refresh token belongs to")
    @Parameter(name = RefreshTokenCookie.TRANSPORT_HEADER, in = ParameterIn.HEADER, description = TRANSPORT)
    public ApiResponse<Void> logout(@Valid @RequestBody(required = false) RefreshTokenRequest request,
                                    HttpServletRequest http, HttpServletResponse response) {
        boolean byCookie = cookie.requestedBy(http);
        String token = token(request, byCookie, http);
        if (token != null) {
            authService.logout(token);
        }
        if (byCookie) {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.cleared());
        }
        return ApiResponse.ok(null);
    }

    /** The refresh token of a request: from the cookie for a client that uses it, else from the body. */
    private String token(RefreshTokenRequest request, boolean byCookie, HttpServletRequest http) {
        if (byCookie) {
            return cookie.read(http);
        }
        return request == null || request.refreshToken() == null || request.refreshToken().isBlank()
                ? null : request.refreshToken();
    }

    private AuthResponse deliver(AuthResponse session, boolean byCookie, HttpServletResponse response) {
        if (!byCookie) {
            return session;
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.holding(session.refreshToken()));
        return session.withoutRefreshToken();
    }
}
