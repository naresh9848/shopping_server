package com.ecommerce.exception;

import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.UnauthorizedException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** Ensures authentication failures return the uniform JSON error envelope. */
@Provider
public class UnauthorizedExceptionMapper implements ExceptionMapper<UnauthorizedException> {

    @Context
    UriInfo uriInfo;

    @Override
    public Response toResponse(UnauthorizedException exception) {
        return ErrorResponses.build(401, "Unauthorized", "UNAUTHORIZED",
                "Authentication is required to access this resource", path());
    }

    @Provider
    public static class AuthenticationFailedMapper implements ExceptionMapper<AuthenticationFailedException> {
        @Context
        UriInfo uriInfo;

        @Override
        public Response toResponse(AuthenticationFailedException exception) {
            return ErrorResponses.build(401, "Unauthorized", "UNAUTHORIZED",
                    "Invalid or expired authentication token", uriInfo != null ? uriInfo.getRequestUri().getPath() : null);
        }
    }

    private String path() {
        return uriInfo != null ? uriInfo.getRequestUri().getPath() : null;
    }
}
