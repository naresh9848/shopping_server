package com.ecommerce.util;

import java.util.List;
import java.util.function.Function;

/** Standard paginated response envelope. Pages are zero-based. */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
        int safeSize = size <= 0 ? 1 : size;
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(content, page, safeSize, totalElements, totalPages, page <= 0, totalPages == 0 || page >= totalPages - 1);
    }

    public static <T> PageResponse<T> empty(int page, int size) {
        return new PageResponse<>(List.of(), page, size, 0, 0, true, true);
    }

    public <R> PageResponse<R> map(Function<T, R> mapper) {
        return new PageResponse<>(content.stream().map(mapper).toList(), page, size, totalElements, totalPages, first, last);
    }
}
