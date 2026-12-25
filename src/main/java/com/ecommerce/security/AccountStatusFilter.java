package com.ecommerce.security;

import com.ecommerce.entity.User;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.exception.ApiExceptionMapper;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.util.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.List;

/**
 * Re-validates every authenticated request against the database:
 * the account must exist, be ACTIVE, and the token version must match (so password changes and
 * "logout all sessions" invalidate previously issued access tokens immediately).
 */
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHORIZATION)
public class AccountStatusFilter implements ContainerRequestFilter {

    @Inject
    JsonWebToken jwt;

    @Inject
    UserRepository userRepository;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public void filter(ContainerRequestContext requestContext) {
        if (requestContext.getSecurityContext() == null || requestContext.getSecurityContext().getUserPrincipal() == null) {
            return;
        }
        String subject;
        try {
            subject = jwt.getSubject();
        } catch (Exception e) {
            return;
        }
        if (subject == null || subject.isBlank()) {
            return;
        }
        Long userId;
        try {
            userId = Long.parseLong(subject);
        } catch (NumberFormatException e) {
            abort(requestContext, 401, "INVALID_TOKEN", "Invalid authentication token");
            return;
        }
        User user = userRepository.findActiveById(userId).orElse(null);
        if (user == null) {
            abort(requestContext, 401, "ACCOUNT_NOT_FOUND", "This account no longer exists");
            return;
        }
        if (user.status != UserStatus.ACTIVE) {
            abort(requestContext, 403, "ACCOUNT_DISABLED", "Your account is not active. Please contact support.");
            return;
        }
        Object versionClaim = jwt.getClaim(JwtService.CLAIM_TOKEN_VERSION);
        int tokenVersion = readIntClaim(versionClaim);
        if (tokenVersion != user.tokenVersion) {
            abort(requestContext, 401, "TOKEN_REVOKED", "Your session is no longer valid. Please sign in again.");
        }
    }

    /** SmallRye returns numeric JWT claims as Jakarta JSON numbers, which are not {@link Number} instances. */
    private int readIntClaim(Object claim) {
        if (claim instanceof Number number) {
            return number.intValue();
        }
        if (claim instanceof jakarta.json.JsonNumber jsonNumber) {
            return jsonNumber.intValue();
        }
        if (claim instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }
        return -1;
    }

    private void abort(ContainerRequestContext ctx, int status, String code, String message) {
        ApiError error = ApiError.of(status, ApiExceptionMapper.reason(status), code, message,
                ctx.getUriInfo() != null ? ctx.getUriInfo().getRequestUri().getPath() : null);
        try {
            String json = objectMapper.writeValueAsString(error);
            ctx.abortWith(Response.status(status).type(MediaType.APPLICATION_JSON).entity(json).build());
        } catch (Exception e) {
            ctx.abortWith(Response.status(status).type(MediaType.APPLICATION_JSON).entity("{\"message\":\"" + message + "\"}").build());
        }
    }
}
