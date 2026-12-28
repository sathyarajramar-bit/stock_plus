package com.stockpulse.auth.security;

import com.stockpulse.common.api.ApiError;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes authentication and authorisation failures in the standard response
 * envelope. They are raised in the security filters, before a request reaches
 * a controller, so the global exception handler never sees them.
 */
@Component
public class SecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    public SecurityErrorHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        if (ex instanceof InvalidBearerTokenException) {
            write(response, ErrorCode.TOKEN_INVALID, "Your session has expired or is not valid. Please sign in again.");
        } else {
            write(response, ErrorCode.UNAUTHORIZED, "Sign in to access this resource.");
        }
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        write(response, ErrorCode.FORBIDDEN, "You do not have permission to access this resource.");
    }

    /** Writes a refusal decided in a filter, in the standard response envelope. */
    public void write(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        ApiError error = new ApiError(code.name(), message, List.of(), MDC.get(RequestIdFilter.MDC_KEY));
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getOutputStream(), ApiResponse.fail(error));
    }
}
