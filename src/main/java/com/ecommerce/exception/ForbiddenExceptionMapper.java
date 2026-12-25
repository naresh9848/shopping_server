package com.ecommerce.exception;

import io.quarkus.security.ForbiddenException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Maps role-based authorization failures to HTTP 403 with the uniform JSON envelope. */
@Provider
public class ForbiddenExceptionMapper implements ExceptionMapper<ForbiddenException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(ForbiddenException exception) {
        String path = uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
        return ErrorResponses.build(403, "Forbidden", "FORBIDDEN",
                "You do not have permission to access this resource", path);
    }
}
