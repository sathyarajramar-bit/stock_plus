package com.stockpulse.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;

/**
 * The single JSON envelope returned by every endpoint, so that all clients
 * (Angular now, Flutter later) parse one shape.
 *
 * @param success   true when the request was served, false when {@code error} is set
 * @param data      the payload; absent on failure
 * @param error     the failure description; absent on success
 * @param meta      pagination details; present only for paged results
 * @param timestamp when the response was produced (UTC)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, T data, ApiError error, PageMeta meta, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, null, Instant.now());
    }

    public static <T> ApiResponse<List<T>> page(Page<T> page) {
        return new ApiResponse<>(true, page.getContent(), null, PageMeta.of(page), Instant.now());
    }

    /** A payload that carries one page of a larger result, with that page's details in {@code meta}. */
    public static <T> ApiResponse<T> page(T data, Page<?> page) {
        return new ApiResponse<>(true, data, null, PageMeta.of(page), Instant.now());
    }

    public static <T> ApiResponse<T> fail(ApiError error) {
        return new ApiResponse<>(false, null, error, null, Instant.now());
    }
}
