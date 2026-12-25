package com.ecommerce.service;

import com.ecommerce.dto.analytics.AnalyticsDtos.AnalyticsOverviewResponse;
import com.ecommerce.dto.analytics.AnalyticsDtos.DailyAnalyticsPoint;
import com.ecommerce.dto.analytics.AnalyticsDtos.FunnelStep;
import com.ecommerce.dto.analytics.AnalyticsDtos.TopAddedProductResponse;
import com.ecommerce.dto.analytics.AnalyticsDtos.TopPageResponse;
import com.ecommerce.dto.analytics.AnalyticsDtos.VisitRequest;
import com.ecommerce.entity.CartEvent;
import com.ecommerce.entity.SiteVisit;
import com.ecommerce.repository.CartEventRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.SiteVisitRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Records storefront traffic and add-to-cart activity, and aggregates the admin analytics view. */
@ApplicationScoped
public class AnalyticsService {

    private static final Pattern VISITOR_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");
    private static final int TOP_LIMIT = 10;

    @Inject
    SiteVisitRepository siteVisitRepository;

    @Inject
    CartEventRepository cartEventRepository;

    @Inject
    OrderRepository orderRepository;

    @Transactional
    public void recordVisit(Long userId, String clientIp, String userAgent, VisitRequest request) {
        String path = normalizePath(request.path());
        if (path == null || isExcludedPath(path)) {
            return;
        }
        SiteVisit visit = new SiteVisit();
        visit.visitorId = request.visitorId();
        visit.sessionId = trimToNull(request.sessionId());
        visit.userId = userId;
        visit.path = path;
        visit.referrer = truncate(trimToNull(request.referrer()), 1000);
        visit.userAgent = truncate(trimToNull(userAgent), 500);
        visit.ipAddress = truncate(trimToNull(clientIp), 64);
        siteVisitRepository.persist(visit);
    }

    /** Records an add-to-cart action in its own transaction so analytics can never block shopping. */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void recordCartAdd(Long userId, String visitorId, String guestToken, Long productId,
                              String productName, int quantity) {
        if (quantity <= 0) {
            return;
        }
        String resolvedVisitor = validVisitorId(visitorId) ? visitorId
                : (validVisitorId(guestToken) ? guestToken : null);
        if (userId == null && resolvedVisitor == null) {
            return;
        }
        CartEvent event = new CartEvent();
        event.userId = userId;
        event.visitorId = resolvedVisitor;
        event.productId = productId;
        event.productName = truncate(productName == null || productName.isBlank() ? "Product" : productName, 200);
        event.quantity = quantity;
        cartEventRepository.persist(event);
    }

    @Transactional
    public AnalyticsOverviewResponse overview(int requestedDays) {
        int days = Math.min(Math.max(requestedDays, 1), 365);
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate firstDay = today.minusDays(days - 1L);
        Instant from = firstDay.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        // All-time totals.
        long totalVisitors = siteVisitRepository.countDistinctVisitors();
        long totalPageViews = siteVisitRepository.countPageViews();
        long totalSessions = siteVisitRepository.countSessions();
        long todayVisitors = siteVisitRepository.countDistinctVisitors(today.atStartOfDay(ZoneOffset.UTC).toInstant(), to);
        long todayPageViews = siteVisitRepository.countPageViews(today.atStartOfDay(ZoneOffset.UTC).toInstant(), to);

        long shoppersAddedToCart = cartEventRepository.countDistinctShoppers();
        long addToCartEvents = cartEventRepository.countEvents();
        long customersAddedToCart = cartEventRepository.countDistinctCustomers();
        long guestsAddedToCart = Math.max(0, shoppersAddedToCart - customersAddedToCart);

        long customersOrdered = orderRepository.countDistinctCustomers();
        long totalOrders = orderRepository.countAll();
        long repeatCustomers = orderRepository.countRepeatCustomers();

        // Selected date range.
        long visitorsInRange = siteVisitRepository.countDistinctVisitors(from, to);
        long pageViewsInRange = siteVisitRepository.countPageViews(from, to);
        long sessionsInRange = siteVisitRepository.countSessions(from, to);

        long shoppersAddedToCartInRange = cartEventRepository.countDistinctShoppers(from, to);
        long addToCartEventsInRange = cartEventRepository.countEvents(from, to);
        long customersAddedToCartInRange = cartEventRepository.countDistinctCustomers(from, to);
        long guestsAddedToCartInRange = Math.max(0, shoppersAddedToCartInRange - customersAddedToCartInRange);

        long customersOrderedInRange = orderRepository.countDistinctCustomers(from, to);
        long ordersInRange = orderRepository.countOrdersBetween(from, to);

        Map<String, Object[]> visitDaily = indexByDay(siteVisitRepository.dailyStats(from, to));
        Map<String, Object[]> cartDaily = indexByDay(cartEventRepository.dailyStats(from, to));
        Map<String, Object[]> orderDaily = indexByDay(orderRepository.dailyAnalytics(from, to));

        List<DailyAnalyticsPoint> daily = new ArrayList<>(days);
        for (LocalDate day = firstDay; !day.isAfter(today); day = day.plusDays(1)) {
            String key = day.toString();
            Object[] visits = visitDaily.get(key);
            Object[] carts = cartDaily.get(key);
            Object[] orders = orderDaily.get(key);
            daily.add(new DailyAnalyticsPoint(
                    day,
                    visits == null ? 0L : longAt(visits, 2),
                    visits == null ? 0L : longAt(visits, 1),
                    visits == null ? 0L : longAt(visits, 3),
                    carts == null ? 0L : longAt(carts, 1),
                    carts == null ? 0L : longAt(carts, 2),
                    orders == null ? 0L : longAt(orders, 1),
                    orders == null ? 0L : longAt(orders, 2)));
        }

        List<TopPageResponse> topPages = siteVisitRepository.topPages(from, to, TOP_LIMIT).stream()
                .map(row -> new TopPageResponse(row[0].toString(), longAt(row, 1), longAt(row, 2)))
                .toList();

        List<TopAddedProductResponse> topAddedProducts = cartEventRepository.topProducts(from, to, TOP_LIMIT).stream()
                .map(row -> new TopAddedProductResponse(
                        row[0] == null ? null : ((Number) row[0]).longValue(),
                        row[1].toString(),
                        longAt(row, 2),
                        longAt(row, 3),
                        longAt(row, 4)))
                .toList();

        double visitorToCartRate = percent(shoppersAddedToCartInRange, visitorsInRange);
        double cartToOrderRate = percent(customersOrderedInRange, shoppersAddedToCartInRange);
        double visitorToOrderRate = percent(customersOrderedInRange, visitorsInRange);

        List<FunnelStep> funnel = List.of(
                new FunnelStep("visitors", "Visitors", visitorsInRange,
                        visitorsInRange == 0 ? 0.0 : 100.0, visitorsInRange == 0 ? 0.0 : 100.0),
                new FunnelStep("added_to_cart", "Added to cart", shoppersAddedToCartInRange,
                        visitorToCartRate, visitorToCartRate),
                new FunnelStep("ordered", "Ordered", customersOrderedInRange,
                        visitorToOrderRate, cartToOrderRate));

        return new AnalyticsOverviewResponse(
                from, to, days, now,
                totalVisitors, totalPageViews, totalSessions,
                visitorsInRange, pageViewsInRange, sessionsInRange,
                todayVisitors, todayPageViews,
                shoppersAddedToCart, shoppersAddedToCartInRange, addToCartEvents, addToCartEventsInRange,
                customersAddedToCart, guestsAddedToCart, customersAddedToCartInRange, guestsAddedToCartInRange,
                customersOrdered, customersOrderedInRange, totalOrders, ordersInRange, repeatCustomers,
                visitorToCartRate, cartToOrderRate, visitorToOrderRate,
                funnel, daily, topPages, topAddedProducts);
    }

    private Map<String, Object[]> indexByDay(List<Object[]> rows) {
        Map<String, Object[]> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put(row[0].toString(), row);
        }
        return result;
    }

    private long longAt(Object[] row, int index) {
        if (index >= row.length || row[index] == null) {
            return 0L;
        }
        return row[index] instanceof Number number ? number.longValue() : 0L;
    }

    private double percent(long part, long whole) {
        if (whole <= 0) {
            return 0.0;
        }
        return Math.round((part * 1000.0) / whole) / 10.0;
    }

    private String normalizePath(String path) {
        if (path == null) {
            return null;
        }
        String trimmed = path.trim();
        int query = trimmed.indexOf('?');
        if (query >= 0) {
            trimmed = trimmed.substring(0, query);
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        return truncate(trimmed, 512);
    }

    /** Staff workspaces are not storefront visitors. */
    private boolean isExcludedPath(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.equals("/admin") || lower.startsWith("/admin/")
                || lower.equals("/delivery") || lower.startsWith("/delivery/")
                || lower.startsWith("/api") || lower.equals("/q") || lower.startsWith("/q/")
                || lower.startsWith("/uploads/");
    }

    private boolean validVisitorId(String value) {
        return value != null && VISITOR_ID.matcher(value).matches();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}
