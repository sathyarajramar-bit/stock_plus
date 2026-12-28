package com.stockpulse.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * Stable error codes exposed to API clients. Clients branch on the code, never
 * on the message text, so a code must not be renamed once released.
 *
 * <p>Where several codes share an HTTP status, the general one is declared
 * first: {@link #fromStatus} returns the first match.
 */
public enum ErrorCode {

    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST),
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),

    /** No credentials were sent, or they are not valid for this request. */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    /** Wrong email or password at sign-in. */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    /** The access or refresh token is expired, revoked or malformed: sign in again. */
    TOKEN_INVALID(HttpStatus.UNAUTHORIZED),

    FORBIDDEN(HttpStatus.FORBIDDEN),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN),

    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    CONFLICT(HttpStatus.CONFLICT),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    /** Too many failed sign-in attempts; the account is locked for a while. */
    ACCOUNT_LOCKED(HttpStatus.LOCKED),
    /** Too many requests from one client in a short time. */
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    /**
     * Maps an HTTP status raised by the web framework itself to the general code for it.
     */
    public static ErrorCode fromStatus(HttpStatusCode status) {
        for (ErrorCode code : values()) {
            if (code.status.value() == status.value()) {
                return code;
            }
        }
        return status.is4xxClientError() ? MALFORMED_REQUEST : INTERNAL_ERROR;
    }
}
