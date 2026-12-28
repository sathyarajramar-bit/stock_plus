package com.stockpulse.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * @param code      stable machine-readable code from {@link com.stockpulse.common.exception.ErrorCode}
 * @param message   human-readable summary, safe to show to the user
 * @param details   per-field problems for validation failures; absent otherwise
 * @param requestId correlation id of the request, also present in the server logs
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(String code, String message, List<FieldViolation> details, String requestId) {

    public record FieldViolation(String field, String message) {
    }
}
