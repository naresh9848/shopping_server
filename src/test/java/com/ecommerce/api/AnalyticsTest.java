package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class AnalyticsTest extends ApiTestBase {

    private static Map<String, Object> visitBody(String visitorId, String sessionId, String path, String referrer) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("visitorId", visitorId);
        body.put("sessionId", sessionId);
        body.put("path", path);
        if (referrer != null) {
            body.put("referrer", referrer);
        }
        return body;
    }

    private static JsonPath analytics(String token, int days) {
        return json(token).queryParam("days", days)
                .get("/api/v1/admin/analytics")
                .then().statusCode(200)
                .extract().jsonPath();
    }

    @Test
    @SuppressWarnings("unchecked")
    void visitsAreTrackedAndAdminsCanSeeTrafficOverview() {
        String suffix = String.valueOf(System.nanoTime());
        String visitorOne = "visitor-one-" + suffix;
        String visitorTwo = "visitor-two-" + suffix;
        String visitorBlocked = "visitor-blocked-" + suffix;
        String specialPath = "/products/analytics-test-" + suffix;

        JsonPath before = analytics(adminToken(), 7);

        // Anonymous storefront page views.
        json().body(visitBody(visitorOne, "session-one-" + suffix, "/", "https://example.com"))
                .post("/api/v1/analytics/visit").then().statusCode(204);
        json().body(visitBody(visitorOne, "session-one-" + suffix, specialPath, null))
                .post("/api/v1/analytics/visit").then().statusCode(204);
        json().body(visitBody(visitorTwo, "session-two-" + suffix, "/cart", null))
                .post("/api/v1/analytics/visit").then().statusCode(204);
        // A signed-in customer visiting the storefront is still one tracked visitor.
        Auth customer = registerCustomer();
        json(customer.token()).body(visitBody("visitor-three-" + suffix, "session-three-" + suffix, "/products", null))
                .post("/api/v1/analytics/visit").then().statusCode(204);

        // Staff pages are ignored by the tracker.
        json().body(visitBody(visitorBlocked, "session-blocked-" + suffix, "/admin/orders", null))
                .post("/api/v1/analytics/visit").then().statusCode(204);
        json().body(visitBody(visitorBlocked, "session-blocked-" + suffix, "/delivery", null))
                .post("/api/v1/analytics/visit").then().statusCode(204);

        // Invalid payloads are rejected.
        json().body(visitBody("short", "session-valid-" + suffix, "/", null))
                .post("/api/v1/analytics/visit").then().statusCode(400);
        json().body(visitBody("visitor-valid-" + suffix, "session-valid-" + suffix, " ", null))
                .post("/api/v1/analytics/visit").then().statusCode(400);

        // Only admin/manager roles can read analytics.
        json().get("/api/v1/admin/analytics").then().statusCode(401);
        json(customer.token()).get("/api/v1/admin/analytics").then().statusCode(403);
        json(managerToken()).get("/api/v1/admin/analytics").then().statusCode(200);

        JsonPath after = analytics(adminToken(), 7);

        assertTrue(after.getLong("visitorsInRange") >= before.getLong("visitorsInRange") + 3,
                "three unique visitors should be counted (staff pages excluded)");
        assertTrue(after.getLong("pageViewsInRange") >= before.getLong("pageViewsInRange") + 4);
        assertTrue(after.getLong("sessionsInRange") >= before.getLong("sessionsInRange") + 3);
        assertTrue(after.getLong("totalVisitors") >= after.getLong("visitorsInRange"));
        assertTrue(after.getLong("totalPageViews") >= after.getLong("pageViewsInRange"));
        assertTrue(after.getLong("todayVisitors") >= 1);
        assertTrue(after.getLong("todayPageViews") >= 1);
        assertNotNull(after.getString("from"));
        assertNotNull(after.getString("to"));
        assertNotNull(after.getString("generatedAt"));

        // Range series covers every day including today.
        List<Map<String, Object>> daily = after.getList("daily");
        assertEquals(7, daily.size());
        long dailyPageViews = daily.stream().mapToLong(day -> ((Number) day.get("pageViews")).longValue()).sum();
        assertTrue(dailyPageViews >= after.getLong("pageViewsInRange"));

        // Funnel starts with visitors and exposes conversion percentages.
        List<Map<String, Object>> funnel = after.getList("funnel");
        assertEquals(3, funnel.size());
        assertEquals("visitors", funnel.get(0).get("key"));
        assertEquals(after.getLong("visitorsInRange"), ((Number) funnel.get(0).get("count")).longValue());
        assertTrue(after.getDouble("visitorToCartRate") >= 0.0);
        assertTrue(after.getDouble("visitorToOrderRate") >= 0.0);

        List<Map<String, Object>> topPages = after.getList("topPages");
        assertTrue(topPages.stream().anyMatch(page -> specialPath.equals(page.get("path"))));

        // Range size is clamped to valid bounds.
        assertEquals(1, analytics(adminToken(), 0).getList("daily").size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void addToCartAndOrderActivityIsTrackedPerShopperAndCustomer() {
        String suffix = String.valueOf(System.nanoTime());
        Auth customer = registerCustomer();
        long productId = productBySlug(KURTI_SLUG).getLong("id");
        String productName = productBySlug(KURTI_SLUG).getString("name");

        JsonPath before = analytics(adminToken(), 30);

        // Signed-in customer adds the product twice (two events, one shopper).
        Map<String, Object> addBody = Map.of("productId", productId, "quantity", 1);
        json(customer.token()).header("X-Visitor-Id", "cart-visitor-" + suffix)
                .body(addBody).post("/api/v1/cart/items").then().statusCode(200);
        json(customer.token()).header("X-Visitor-Id", "cart-visitor-" + suffix)
                .body(addBody).post("/api/v1/cart/items").then().statusCode(200);

        // A guest adds the same product (another shopper, tracked by visitor id).
        String guestVisitor = "guest-cart-" + suffix;
        json().header("X-Visitor-Id", guestVisitor)
                .body(addBody).post("/api/v1/cart/items").then().statusCode(200);

        JsonPath afterCart = analytics(adminToken(), 30);
        assertTrue(afterCart.getLong("addToCartEventsInRange") >= before.getLong("addToCartEventsInRange") + 3);
        assertTrue(afterCart.getLong("shoppersAddedToCartInRange") >= before.getLong("shoppersAddedToCartInRange") + 2,
                "two signed-in adds are one shopper; the guest is a second shopper");
        assertTrue(afterCart.getLong("customersAddedToCartInRange") >= before.getLong("customersAddedToCartInRange") + 1);
        assertTrue(afterCart.getLong("guestsAddedToCartInRange") >= before.getLong("guestsAddedToCartInRange") + 1);
        assertTrue(afterCart.getLong("shoppersAddedToCart") >= afterCart.getLong("shoppersAddedToCartInRange"));
        assertTrue(afterCart.getLong("addToCartEvents") >= afterCart.getLong("addToCartEventsInRange"));

        List<Map<String, Object>> topProducts = afterCart.getList("topAddedProducts");
        Map<String, Object> tracked = topProducts.stream()
                .filter(item -> productName.equals(item.get("productName")))
                .findFirst().orElse(null);
        assertNotNull(tracked, "added product should appear in top added-to-cart products");
        assertTrue(((Number) tracked.get("addToCartActions")).longValue() >= 2);

        // The customer places an order: both customers ordered and orders increase.
        long addressId = createAddress(customer.token());
        placeCodOrder(customer.token(), addressId, "STANDARD", null);

        JsonPath afterOrder = analytics(adminToken(), 30);
        assertTrue(afterOrder.getLong("customersOrdered") >= afterCart.getLong("customersOrdered") + 1);
        assertTrue(afterOrder.getLong("customersOrderedInRange") >= afterCart.getLong("customersOrderedInRange") + 1);
        assertTrue(afterOrder.getLong("ordersInRange") >= afterCart.getLong("ordersInRange") + 1);
        assertTrue(afterOrder.getLong("totalOrders") >= afterCart.getLong("totalOrders") + 1);
        assertTrue(afterOrder.getLong("repeatCustomers") >= 0);
        assertTrue(afterOrder.getDouble("cartToOrderRate") >= 0.0);
    }
}
