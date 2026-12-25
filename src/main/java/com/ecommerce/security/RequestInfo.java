package com.ecommerce.security;

import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

/** Request metadata used for audit logs and refresh-token bookkeeping. */
@RequestScoped
public class RequestInfo {

    @Inject
    RoutingContext routingContext;

    public String clientIp() {
        try {
            String forwarded = routingContext.request().getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return routingContext.request().remoteAddress() != null ? routingContext.request().remoteAddress().host() : null;
        } catch (Exception e) {
            return null;
        }
    }

    public String userAgent() {
        try {
            String ua = routingContext.request().getHeader("User-Agent");
            return ua != null && ua.length() > 250 ? ua.substring(0, 250) : ua;
        } catch (Exception e) {
            return null;
        }
    }
}
