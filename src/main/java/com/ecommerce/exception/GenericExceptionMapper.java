package com.ecommerce.exception;

import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/** Last-resort mapper: logs unexpected errors and returns a generic 500 envelope (no stack traces to clients). */
@Provider
public class GenericExceptionMapper implements ExceptionMapper<Throwable> {

    private static final Logger LOG = Logger.getLogger(GenericExceptionMapper.class);

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(Throwable exception) {
        String path = uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
        LOG.errorf(exception, "Unhandled exception while processing %s", path);
        return ErrorResponses.build(500, "Internal Server Error", "INTERNAL_ERROR",
                "An unexpected error occurred. Please try again later.", path);
    }
}
