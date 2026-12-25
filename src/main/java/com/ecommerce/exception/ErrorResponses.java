package com.ecommerce.exception;

import com.ecommerce.util.ApiError;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

final class ErrorResponses {

    private ErrorResponses() {
    }

    static Response build(int status, String error, String code, String message, String path) {
        return json(status, ApiError.of(status, error, code, message, path));
    }

    static Response build(int status, String error, String code, String message, String path, List<ApiError.FieldError> fieldErrors) {
        return json(status, ApiError.validation(status, error, code, message, path, fieldErrors));
    }

    private static Response json(int status, ApiError body) {
        return Response.status(status).type(MediaType.APPLICATION_JSON_TYPE).entity(body).build();
    }
}
