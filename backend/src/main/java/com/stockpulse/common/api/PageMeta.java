package com.stockpulse.common.api;

import org.springframework.data.domain.Page;

/**
 * Pagination details of a paged response. {@code page} is zero-based.
 */
public record PageMeta(int page, int size, long totalElements, int totalPages) {

    public static PageMeta of(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
