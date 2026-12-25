package com.ecommerce.exception;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Normalises JAX-RS framework exceptions (404 on unknown routes, 405, 415, ...) into the API error envelope. */
@Provider
public class WebApplicationExceptionMapper implements ExceptionMapper<WebApplicationException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(WebApplicationException exception) {
        Response original = exception.getResponse();
        int status = original != null ? original.getStatus() : 500;
        String path = uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
        String message = switch (status) {
            case 404 -> "The requested resource was not found";
            case 405 -> "HTTP method is not supported for this resource";
            case 415 -> "Unsupported media type";
            case 400 -> "Malformed request";
            default -> ApiExceptionMapper.reason(status);
        };
        String code = switch (status) {
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            case 400 -> "BAD_REQUEST";
            default -> "HTTP_" + status;
        };
        return ErrorResponses.build(status, ApiExceptionMapper.reason(status), code, message, path);
    }
}
