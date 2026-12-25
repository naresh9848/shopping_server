package com.ecommerce.exception;

import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

import java.util.List;

/** Maps expected {@link ApiException}s to the uniform error envelope. */
@Provider
public class ApiExceptionMapper implements ExceptionMapper<ApiException> {

    private static final Logger LOG = Logger.getLogger(ApiExceptionMapper.class);

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(ApiException exception) {
        int status = exception.getStatus();
        if (status >= 500) {
            LOG.errorf(exception, "API error %s: %s", exception.getCode(), exception.getMessage());
        } else {
            LOG.debugf("API error %d %s: %s", status, exception.getCode(), exception.getMessage());
        }
        String path = uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
        return ErrorResponses.build(status, reason(status), exception.getCode(), exception.getMessage(), path, List.of());
    }

    public static String reason(int status) {
        return switch (status) {
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 402 -> "Payment Required";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 409 -> "Conflict";
            case 415 -> "Unsupported Media Type";
            case 422 -> "Unprocessable Entity";
            case 423 -> "Locked";
            case 429 -> "Too Many Requests";
            case 503 -> "Service Unavailable";
            default -> status >= 500 ? "Internal Server Error" : "Error";
        };
    }
}
