package com.ecommerce.security;

import com.ecommerce.config.AppProperties;
import com.ecommerce.exception.ApiExceptionMapper;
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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window rate limiter for authentication endpoints (per client IP and endpoint group).
 * Suitable for a single instance; for horizontal scaling back this with a shared store such as Redis.
 */
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHENTICATION - 100)
public class RateLimitFilter implements ContainerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000L;
    private static final int MAX_BUCKETS = 20_000;

    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    @Inject
    AppProperties properties;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public void filter(ContainerRequestContext ctx) {
        if (!"POST".equalsIgnoreCase(ctx.getMethod())) {
            return;
        }
        String path = ctx.getUriInfo().getPath();
        if (path == null || !path.startsWith("/api/v1/auth/")) {
            return;
        }
        String endpoint = path.substring("/api/v1/".length());
        int limit = isStrictEndpoint(endpoint)
                ? properties.security().loginRateLimitPerMinute()
                : properties.security().authRateLimitPerMinute();
        if (limit <= 0) {
            return;
        }
        String clientIp = clientIp(ctx);
        String key = clientIp + "|" + (isStrictEndpoint(endpoint) ? "strict" : "auth");
        if (buckets.size() > MAX_BUCKETS) {
            buckets.clear();
        }
        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        long now = System.currentTimeMillis();
        long retryAfter;
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_MILLIS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                retryAfter = Math.max(1, (WINDOW_MILLIS - (now - timestamps.peekFirst())) / 1000);
            } else {
                timestamps.addLast(now);
                return;
            }
        }
        ApiError error = ApiError.of(429, "Too Many Requests", "RATE_LIMITED",
                "Too many requests. Please try again in " + retryAfter + " seconds.", path);
        ctx.abortWith(Response.status(429)
                .header("Retry-After", String.valueOf(retryAfter))
                .type(MediaType.APPLICATION_JSON)
                .entity(toJson(error))
                .build());
    }

    private boolean isStrictEndpoint(String endpoint) {
        return endpoint.equals("auth/login") || endpoint.equals("auth/forgot-password")
                || endpoint.equals("auth/reset-password") || endpoint.equals("auth/register");
    }

    private String clientIp(ContainerRequestContext ctx) {
        String forwarded = ctx.getHeaderString("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return ctx.getHeaderString("X-Real-IP") != null ? ctx.getHeaderString("X-Real-IP") : "unknown";
    }

    private String toJson(ApiError error) {
        try {
            return objectMapper.writeValueAsString(error);
        } catch (Exception e) {
            return "{\"status\":429,\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests\"}";
        }
    }
}
