package com.stockpulse.common.exception;

import com.stockpulse.common.api.ApiError;
import com.stockpulse.common.api.ApiError.FieldViolation;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.web.RequestIdFilter;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every failure into the standard {@link ApiResponse} envelope.
 *
 * <p>Extending {@link ResponseEntityExceptionHandler} routes all exceptions that
 * Spring MVC raises itself (unknown path, wrong method, unreadable body, ...)
 * through {@link #handleExceptionInternal}, so they get the same shape as our own.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
        log.info("Business rule failure [{}]: {}", ex.getErrorCode(), ex.getMessage());
        return respond(ex.getErrorCode(), ex.getMessage(), List.of());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        List<FieldViolation> details = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(lastNode(v.getPropertyPath().toString()), v.getMessage()))
                .toList();
        return respond(ErrorCode.VALIDATION_FAILED, "Request validation failed", details);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        List<FieldViolation> details = List.of(new FieldViolation(ex.getName(), "has an invalid value"));
        return respond(ErrorCode.VALIDATION_FAILED, "Request validation failed", details);
    }

    /** Two requests changed the same record at once; the later one loses and has to retry. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> handleConcurrentUpdate(OptimisticLockingFailureException ex) {
        log.info("Concurrent update rejected: {}", ex.getMessage());
        return respond(ErrorCode.CONFLICT, "The data was changed by another request. Please try again.", List.of());
    }

    /**
     * Anything unexpected: log it in full, tell the client nothing about the internals.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return respond(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred. Please try again later.", List.of());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> details = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldViolation(e.getField(), e.getDefaultMessage()))
                .toList();
        ApiResponse<Void> body = ApiResponse.fail(error(ErrorCode.VALIDATION_FAILED, "Request validation failed", details));
        return new ResponseEntity<>(body, headers, ErrorCode.VALIDATION_FAILED.status());
    }

    /** Constraints placed directly on controller method parameters (query and path values). */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> details = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolation(
                                result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        ApiResponse<Void> body = ApiResponse.fail(error(ErrorCode.VALIDATION_FAILED, "Request validation failed", details));
        return new ResponseEntity<>(body, headers, ErrorCode.VALIDATION_FAILED.status());
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ErrorCode code = ErrorCode.fromStatus(statusCode);
        String message;
        if (statusCode.is5xxServerError()) {
            log.error("Request failed with status {}", statusCode.value(), ex);
            message = "An unexpected error occurred. Please try again later.";
        } else {
            log.debug("Request rejected with status {}: {}", statusCode.value(), ex.getMessage());
            message = clientMessage(ex, code);
        }
        ApiResponse<Void> envelope = ApiResponse.fail(error(code, message, List.of()));
        return new ResponseEntity<>(envelope, headers, statusCode);
    }

    private static String clientMessage(Exception ex, ErrorCode code) {
        if (ex instanceof HttpMessageNotReadableException) {
            return "Request body is missing or is not valid JSON";
        }
        return switch (code) {
            case NOT_FOUND -> "The requested resource does not exist";
            case METHOD_NOT_ALLOWED -> "HTTP method is not supported for this resource";
            case UNSUPPORTED_MEDIA_TYPE -> "Content type is not supported";
            default -> "The request could not be processed";
        };
    }

    private static ResponseEntity<ApiResponse<Void>> respond(ErrorCode code, String message, List<FieldViolation> details) {
        return ResponseEntity.status(code.status()).body(ApiResponse.fail(error(code, message, details)));
    }

    private static ApiError error(ErrorCode code, String message, List<FieldViolation> details) {
        return new ApiError(code.name(), message, details, MDC.get(RequestIdFilter.MDC_KEY));
    }

    private static String lastNode(String propertyPath) {
        int dot = propertyPath.lastIndexOf('.');
        return dot < 0 ? propertyPath : propertyPath.substring(dot + 1);
    }
}
