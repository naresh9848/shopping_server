package com.ecommerce.exception;

import com.ecommerce.util.ApiError;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Maps Bean Validation failures (request bodies, query params, path params) to HTTP 400 with field errors. */
@Provider
public class ValidationExceptionMapper implements ExceptionMapper<ConstraintViolationException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(ConstraintViolationException exception) {
        List<ApiError.FieldError> fieldErrors = new ArrayList<>();
        for (ConstraintViolation<?> violation : exception.getConstraintViolations()) {
            String field = fieldName(violation.getPropertyPath());
            fieldErrors.add(new ApiError.FieldError(field, violation.getMessage()));
        }
        fieldErrors.sort(Comparator.comparing(ApiError.FieldError::field));
        String message = fieldErrors.isEmpty()
                ? "Validation failed"
                : "Validation failed: " + fieldErrors.get(0).message();
        String path = uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
        return ErrorResponses.build(400, "Bad Request", "VALIDATION_ERROR", message, path, fieldErrors);
    }

    private String fieldName(Path propertyPath) {
        String name = null;
        for (Path.Node node : propertyPath) {
            name = node.getName();
        }
        if (name == null) {
            return "request";
        }
        // For resource method parameters like create.request.email, keep the DTO field name.
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1) : name;
    }
}
