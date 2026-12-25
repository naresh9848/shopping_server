package com.ecommerce.dto.analytics;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record VisitRequest(
            @NotBlank(message = "visitorId is required")
            @Pattern(regexp = "^[A-Za-z0-9_-]{8,64}$", message = "visitorId must be 8-64 URL-safe characters")
            String visitorId,

            @Pattern(regexp = "^[A-Za-z0-9_-]{8,64}$", message = "sessionId must be 8-64 URL-safe characters")
            String sessionId,

            @NotBlank(message = "path is required")
            @Size(max = 500, message = "path must be at most 500 characters")
            String path,

            @Size(max = 1000, message = "referrer must be at most 1000 characters")
            String referrer) {
    }

    public record FunnelStep(
            String key,
            String label,
            long count,
            /** Share of unique visitors in range, as a percentage (0-100). */
            double conversionFromVisitors,
            /** Share of the preceding funnel step, as a percentage (0-100). */
            double conversionFromPrevious) {
    }

    public record DailyAnalyticsPoint(
            LocalDate date,
            long visitors,
            long pageViews,
            long sessions,
            long addToCartActions,
            long shoppersAddedToCart,
            long orders,
            long customersOrdered) {
    }

    public record TopPageResponse(String path, long views, long uniqueVisitors) {
    }

    public record TopAddedProductResponse(
            Long productId,
            String productName,
            long addToCartActions,
            long units,
            long uniqueShoppers) {
    }

    public record AnalyticsOverviewResponse(
            Instant from,
            Instant to,
            int days,
            Instant generatedAt,
            long totalVisitors,
            long totalPageViews,
            long totalSessions,
            long visitorsInRange,
            long pageViewsInRange,
            long sessionsInRange,
            long todayVisitors,
            long todayPageViews,
            long shoppersAddedToCart,
            long shoppersAddedToCartInRange,
            long addToCartEvents,
            long addToCartEventsInRange,
            long customersAddedToCart,
            long guestsAddedToCart,
            long customersAddedToCartInRange,
            long guestsAddedToCartInRange,
            long customersOrdered,
            long customersOrderedInRange,
            long totalOrders,
            long ordersInRange,
            long repeatCustomers,
            double visitorToCartRate,
            double cartToOrderRate,
            double visitorToOrderRate,
            List<FunnelStep> funnel,
            List<DailyAnalyticsPoint> daily,
            List<TopPageResponse> topPages,
            List<TopAddedProductResponse> topAddedProducts) {
    }
}
