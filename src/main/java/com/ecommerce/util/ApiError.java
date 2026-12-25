package com.ecommerce.util;

import java.time.Instant;
import java.util.List;

/** Uniform error envelope returned by every failing endpoint. */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {
    }

    public static ApiError of(int status, String error, String code, String message, String path) {
        return new ApiError(Instant.now(), status, error, code, message, path, List.of());
    }

    public static ApiError validation(int status, String error, String code, String message, String path, List<FieldError> fieldErrors) {
        return new ApiError(Instant.now(), status, error, code, message, path, fieldErrors == null ? List.of() : fieldErrors);
    }
}
