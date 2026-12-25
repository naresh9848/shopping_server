package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class AdminRbacTest extends ApiTestBase {

    @Test
    void adminEndpointsEnforceRoleBasedAccess() {
        Auth customer = registerCustomer();
        String customerToken = customer.token();
        String manager = managerToken();
        String delivery = login(DELIVERY_EMAIL, DELIVERY_PASSWORD).token();
        String admin = adminToken();

        // anonymous -> 401
        given().accept("application/json").get("/api/v1/admin/dashboard").then().statusCode(401);
        given().accept("application/json").get("/api/v1/admin/customers").then().statusCode(401);
        given().accept("application/json").get("/api/v1/admin/settings").then().statusCode(401);

        // customer -> 403 everywhere under /admin
        for (String path : List.of("/api/v1/admin/dashboard", "/api/v1/admin/products", "/api/v1/admin/orders",
                "/api/v1/admin/customers", "/api/v1/admin/settings", "/api/v1/admin/audit-logs",
                "/api/v1/admin/reports/sales", "/api/v1/admin/coupons", "/api/v1/admin/inventory")) {
            json(customerToken).get(path).then().statusCode(403);
        }
        json(customerToken).body(Map.of("settings", Map.of("announcement", "hacked")))
                .put("/api/v1/admin/settings").then().statusCode(403);
        json(customerToken).body(Map.of("roles", List.of("ADMIN"))).put("/api/v1/admin/customers/" + customer.userId() + "/roles").then().statusCode(403);

        // manager -> allowed on operational endpoints, forbidden on ADMIN-only ones
        json(manager).get("/api/v1/admin/dashboard").then().statusCode(200)
                .body("totalProducts", greaterThan(0));
        json(manager).get("/api/v1/admin/products").then().statusCode(200);
        json(manager).get("/api/v1/admin/orders").then().statusCode(200);
        json(manager).get("/api/v1/admin/customers").then().statusCode(200);
        json(manager).get("/api/v1/admin/settings").then().statusCode(403);
        json(manager).body(Map.of("settings", Map.of("announcement", "nope")))
                .put("/api/v1/admin/settings").then().statusCode(403);
        json(manager).get("/api/v1/admin/audit-logs").then().statusCode(403);
        json(manager).body(Map.of("status", "BLOCKED")).put("/api/v1/admin/customers/" + customer.userId() + "/status").then().statusCode(403);
        json(manager).body(Map.of("roles", List.of("ADMIN"))).put("/api/v1/admin/customers/" + customer.userId() + "/roles").then().statusCode(403);

        // delivery partner -> 403 on all admin endpoints
        json(delivery).get("/api/v1/admin/dashboard").then().statusCode(403);
        json(delivery).get("/api/v1/admin/orders").then().statusCode(403);
        json(delivery).get("/api/v1/admin/customers").then().statusCode(403);
        // ... and customers/staff cannot use the delivery partner API
        json(admin).get("/api/v1/delivery/shipments").then().statusCode(403);
        json(customerToken).get("/api/v1/delivery/shipments").then().statusCode(403);
        given().accept("application/json").get("/api/v1/delivery/shipments").then().statusCode(401);

        // admin can access everything
        json(admin).get("/api/v1/admin/settings").then().statusCode(200);
        json(admin).get("/api/v1/admin/audit-logs").then().statusCode(200);
    }

    @Test
    void adminBlocksCustomerRevokingSessionsAndCanRestoreAccount() {
        Auth customer = registerCustomer();
        long userId = customer.userId();

        // appears in customer search
        JsonPath search = json(adminToken()).queryParam("q", customer.email()).get("/api/v1/admin/customers")
                .then().statusCode(200).extract().jsonPath();
        assertEquals(1, search.getList("content").size());
        assertEquals("ACTIVE", search.getString("content[0].status"));
        JsonPath detail = json(adminToken()).get("/api/v1/admin/customers/" + userId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(customer.email(), detail.getString("customer.email"));
        assertTrue(detail.getList("customer.roles").contains("CUSTOMER"));

        // admin cannot block their own account
        Auth admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        json(admin.token()).body(Map.of("status", "BLOCKED")).put("/api/v1/admin/customers/" + admin.userId() + "/status").then().statusCode(400)
                .body("code", equalTo("CANNOT_CHANGE_OWN_STATUS"));

        // block the customer
        JsonPath blocked = json(adminToken()).body(Map.of("status", "BLOCKED")).put("/api/v1/admin/customers/" + userId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("BLOCKED", blocked.getString("status"));

        // existing access token is rejected immediately, refresh token and login are rejected
        json(customer.token()).get("/api/v1/users/me").then().statusCode(403)
                .body("code", equalTo("ACCOUNT_DISABLED"));
        json().body(Map.of("refreshToken", customer.refreshToken())).post("/api/v1/auth/refresh")
                .then().statusCode(401);
        json().body(Map.of("email", customer.email(), "password", "Test@12345"))
                .post("/api/v1/auth/login").then().statusCode(403)
                .body("code", equalTo("ACCOUNT_DISABLED"));

        // audit trail recorded the change
        json(adminToken()).queryParam("action", "CUSTOMER_STATUS_UPDATED").queryParam("size", 5)
                .get("/api/v1/admin/audit-logs").then().statusCode(200)
                .body("totalElements", greaterThan(0))
                .body("content.action", hasItem("CUSTOMER_STATUS_UPDATED"));

        // restore the account; old tokens stay revoked but a fresh login succeeds
        json(adminToken()).body(Map.of("status", "ACTIVE")).put("/api/v1/admin/customers/" + userId + "/status").then().statusCode(200)
                .body("status", equalTo("ACTIVE"));
        json(customer.token()).get("/api/v1/users/me").then().statusCode(401)
                .body("code", equalTo("TOKEN_REVOKED"));
        json().body(Map.of("refreshToken", customer.refreshToken())).post("/api/v1/auth/refresh")
                .then().statusCode(401);
        Auth relogin = login(customer.email(), "Test@12345");
        json(relogin.token()).get("/api/v1/users/me").then().statusCode(200)
                .body("status", equalTo("ACTIVE"));

        // invalid status payload
        json(adminToken()).body(Map.of("status", "NOT_A_STATUS")).put("/api/v1/admin/customers/" + userId + "/status").then().statusCode(400);
        json(adminToken()).get("/api/v1/admin/customers/999999").then().statusCode(404);
    }

    @Test
    void adminManagesRolesAndImmediatelyAppliesThem() {
        Auth customer = registerCustomer();
        long userId = customer.userId();

        // empty / invalid role lists are rejected
        json(adminToken()).body(Map.of("roles", List.of())).put("/api/v1/admin/customers/" + userId + "/roles").then().statusCode(400);
        json(adminToken()).body(Map.of("roles", List.of("SUPERUSER"))).put("/api/v1/admin/customers/" + userId + "/roles").then().statusCode(400);
        json(adminToken()).body(Map.of("roles", List.of("MANAGER"))).put("/api/v1/admin/customers/999999/roles").then().statusCode(404);

        JsonPath promoted = json(adminToken()).body(Map.of("roles", List.of("MANAGER"))).put("/api/v1/admin/customers/" + userId + "/roles").then().statusCode(200).extract().jsonPath();
        assertEquals(List.of("MANAGER"), promoted.getList("roles"));

        // old token is revoked; new login carries the MANAGER role
        json(customer.token()).get("/api/v1/admin/dashboard").then()
                .statusCode(org.hamcrest.Matchers.anyOf(equalTo(401), equalTo(403)));
        json(customer.token()).get("/api/v1/users/me").then().statusCode(401)
                .body("code", equalTo("TOKEN_REVOKED"));
        json().body(Map.of("refreshToken", customer.refreshToken())).post("/api/v1/auth/refresh")
                .then().statusCode(401);
        Auth staff = login(customer.email(), "Test@12345");
        json(staff.token()).get("/api/v1/admin/dashboard").then().statusCode(200);
        // manager role still does not grant settings access
        json(staff.token()).get("/api/v1/admin/settings").then().statusCode(403);
        json(staff.token()).get("/api/v1/users/me").then().statusCode(200)
                .body("roles", hasItem("MANAGER"));

        // demote back to customer
        json(adminToken()).body(Map.of("roles", List.of("CUSTOMER", "DELIVERY_PARTNER"))).put("/api/v1/admin/customers/" + userId + "/roles").then().statusCode(200);
        Auth demoted = login(customer.email(), "Test@12345");
        json(demoted.token()).get("/api/v1/admin/dashboard").then().statusCode(403);
        json(demoted.token()).get("/api/v1/delivery/shipments").then().statusCode(200);
    }

    @Test
    void adminDashboardReportsInventoryAndSettings() {
        // inventory overview and adjustments
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        long productId = createProduct("Stocked Item " + suffix, "900.00", "800.00", "12", 10);
        JsonPath adjusted = json(adminToken()).body(Map.of("quantityDelta", -8, "lowStockThreshold", 5, "reason", "Damaged stock"))
                .put("/api/v1/admin/inventory/" + productId + "/adjust").then().statusCode(200).extract().jsonPath();
        assertEquals("ADJUSTMENT", adjusted.getString("type"));
        assertEquals(-8, adjusted.getInt("quantity"));
        assertEquals(2, adjusted.getInt("availableAfter"));
        assertNotNull(adjusted.getString("reason"));
        // cannot reduce stock below zero
        json(adminToken()).body(Map.of("quantityDelta", -100, "reason", "Too many"))
                .put("/api/v1/admin/inventory/" + productId + "/adjust").then().statusCode(409);
        json(adminToken()).body(Map.of("quantityDelta", 5, "reason", ""))
                .put("/api/v1/admin/inventory/" + productId + "/adjust").then().statusCode(400);

        // row is flagged low stock (available 2 <= threshold 5) and visible in the lowStockOnly filter
        JsonPath lowStock = json(adminToken()).queryParam("q", "Stocked Item " + suffix).queryParam("lowStockOnly", true)
                .get("/api/v1/admin/inventory").then().statusCode(200).extract().jsonPath();
        assertEquals(1, lowStock.getList("content").size());
        assertEquals(productId, lowStock.getLong("content[0].productId"));
        assertTrue(lowStock.getBoolean("content[0].lowStock"));
        assertEquals(2, lowStock.getInt("content[0].availableStock"));

        JsonPath txns = json(adminToken()).get("/api/v1/admin/inventory/" + productId + "/transactions")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(txns.getList("content.type").stream().anyMatch(t -> t.equals("ADJUSTMENT")));
        assertTrue(txns.getList("content.type").stream().anyMatch(t -> t.equals("INITIAL")));

        // dashboard and reports
        JsonPath dashboard = json(adminToken()).get("/api/v1/admin/dashboard").then().statusCode(200).extract().jsonPath();
        assertTrue(dashboard.getLong("totalOrders") >= 0);
        assertTrue(dashboard.getLong("totalCustomers") >= 1);
        assertNotNull(dashboard.get("ordersByStatus"));
        assertNotNull(dashboard.get("dailySales"));
        assertNotNull(dashboard.get("generatedAt"));

        String from = Instant.now().minus(30, ChronoUnit.DAYS).toString();
        String to = Instant.now().plus(1, ChronoUnit.DAYS).toString();
        JsonPath report = json(adminToken()).queryParam("from", from).queryParam("to", to).queryParam("groupBy", "day")
                .get("/api/v1/admin/reports/sales").then().statusCode(200).extract().jsonPath();
        assertEquals("day", report.getString("groupBy"));
        assertNotNull(report.get("grossRevenue"));
        assertNotNull(report.get("averageOrderValue"));
        assertNotNull(report.get("rows"));
        // invalid dates and grouping
        json(adminToken()).queryParam("from", "not-a-date").get("/api/v1/admin/reports/sales")
                .then().statusCode(400).body("code", equalTo("INVALID_DATE"));
        json(adminToken()).queryParam("from", from).queryParam("to", to).queryParam("groupBy", "century")
                .get("/api/v1/admin/reports/sales").then().statusCode(400);

        Response csv = given().accept("text/csv").header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + adminToken())
                .queryParam("from", from).queryParam("to", to)
                .get("/api/v1/admin/reports/sales/export").then().statusCode(200)
                .contentType(containsString("text/csv")).extract().response();
        String csvBody = csv.asString();
        assertTrue(csvBody.startsWith("period,orders,revenue"));
        assertTrue(csv.header("Content-Disposition").contains("sales-report.csv"));

        // settings: update announcement and return window, reflected by the public endpoint
        List<Map<String, Object>> original = json(adminToken()).get("/api/v1/admin/settings")
                .then().statusCode(200).extract().jsonPath().getList("$");
        Map<String, String> originals = new LinkedHashMap<>();
        for (Map<String, Object> s : original) {
            originals.put(String.valueOf(s.get("key")), s.get("value") == null ? "" : String.valueOf(s.get("value")));
        }
        assertTrue(originals.containsKey("return_window_days"));
        try {
            Map<String, String> updates = new LinkedHashMap<>();
            updates.put("announcement", "Mega festive sale this week");
            updates.put("return_window_days", "10");
            JsonPath updated = json(adminToken()).body(Map.of("settings", updates)).put("/api/v1/admin/settings")
                    .then().statusCode(200).extract().jsonPath();
            assertTrue(updated.getList("key").contains("announcement"));
            JsonPath store = given().accept("application/json").get("/api/v1/settings/store")
                    .then().statusCode(200).extract().jsonPath();
            assertEquals("Mega festive sale this week", store.getString("announcement"));
            assertEquals(10, store.getInt("returnWindowDays"));

            json(adminToken()).body(Map.of("settings", Map.of("return_window_days", "0")))
                    .put("/api/v1/admin/settings").then().statusCode(400);
            json(adminToken()).body(Map.of("settings", Map.of("unknown_key", "x")))
                    .put("/api/v1/admin/settings").then().statusCode(400);
        } finally {
            Map<String, String> restore = new LinkedHashMap<>();
            restore.put("announcement", originals.getOrDefault("announcement", ""));
            restore.put("return_window_days", originals.getOrDefault("return_window_days", "7"));
            json(adminToken()).body(Map.of("settings", restore)).put("/api/v1/admin/settings").then().statusCode(200);
        }
    }

    @Test
    void adminCouponLifecycleAndCheckoutEnforcement() {
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        String code = "TST10" + suffix;
        Map<String, Object> coupon = new LinkedHashMap<>();
        coupon.put("code", code);
        coupon.put("description", "Integration test coupon");
        coupon.put("discountType", "PERCENTAGE");
        coupon.put("discountValue", 10);
        coupon.put("minOrderAmount", 100);
        coupon.put("maxDiscountAmount", 100);
        coupon.put("startDate", Instant.now().minus(1, ChronoUnit.DAYS).toString());
        coupon.put("endDate", Instant.now().plus(10, ChronoUnit.DAYS).toString());
        coupon.put("usageLimit", 10);
        coupon.put("perCustomerLimit", 1);
        coupon.put("firstOrderOnly", false);
        coupon.put("active", true);

        // manager can manage coupons; validation errors surface
        JsonPath created = json(managerToken()).body(coupon).post("/api/v1/admin/coupons")
                .then().statusCode(201).extract().jsonPath();
        long couponId = created.getLong("id");
        assertEquals(code, created.getString("code"));
        assertEquals(0, created.getInt("usageCount"));
        assertTrue(created.getBoolean("currentlyValid"));
        // duplicate code rejected regardless of case
        Map<String, Object> duplicate = new LinkedHashMap<>(coupon);
        duplicate.put("code", code.toLowerCase());
        json(adminToken()).body(duplicate).post("/api/v1/admin/coupons")
                .then().statusCode(409).body("code", equalTo("COUPON_CODE_EXISTS"));
        Map<String, Object> invalidDates = new LinkedHashMap<>(coupon);
        invalidDates.put("code", "BAD" + suffix);
        invalidDates.put("endDate", Instant.now().minus(2, ChronoUnit.DAYS).toString());
        json(adminToken()).body(invalidDates).post("/api/v1/admin/coupons").then().statusCode(400);

        // customer applies it: 549 selling price -> 54.90 off, taxable 494.10, 5% tax 24.71, shipping 49 (below 499)
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        long kurtiId = productBySlug(KURTI_SLUG).getLong("id");
        addToCart(auth.token(), kurtiId, 1);
        JsonPath summary = checkoutSummary(auth.token(), addressId, "STANDARD", code.toLowerCase());
        assertTrue(summary.getBoolean("couponApplied"));
        assertEquals(code, summary.getString("couponCode"));
        assertEqualsMoney("54.90", summary.get("couponDiscount"));
        assertEqualsMoney("494.10", summary.get("taxableAmount"));
        assertEqualsMoney("24.71", summary.get("taxAmount"));
        assertEqualsMoney("49.00", summary.get("shippingAmount"));
        assertEqualsMoney("567.81", summary.get("grandTotal"));

        JsonPath placed = placeCodOrder(auth.token(), addressId, "STANDARD", code);
        assertEqualsMoney("567.81", placed.get("grandTotal"));
        JsonPath afterUse = json(adminToken()).get("/api/v1/admin/coupons/" + couponId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(1, afterUse.getInt("usageCount"));

        // per-customer limit: same customer cannot use it again
        addToCart(auth.token(), kurtiId, 1);
        JsonPath second = checkoutSummary(auth.token(), addressId, "STANDARD", code);
        assertFalse(second.getBoolean("couponApplied"));
        json(auth.token()).body(Map.of("addressId", addressId, "shippingMethodCode", "STANDARD",
                        "paymentMethod", "COD", "couponCode", code))
                .post("/api/v1/checkout/place-order").then().statusCode(400)
                .body("code", equalTo("COUPON_INVALID"));

        // deactivate: a different customer no longer gets it
        json(adminToken()).body(Map.of("active", false)).put("/api/v1/admin/coupons/" + couponId + "/status")
                .then().statusCode(200).body("active", equalTo(false));
        Auth other = registerCustomer();
        long otherAddress = createAddress(other.token());
        addToCart(other.token(), kurtiId, 1);
        JsonPath inactive = checkoutSummary(other.token(), otherAddress, "STANDARD", code);
        assertFalse(inactive.getBoolean("couponApplied"));
        assertEqualsMoney("0.00", inactive.get("couponDiscount"));

        // re-activate with updated discount value
        Map<String, Object> update = new LinkedHashMap<>(coupon);
        update.put("discountValue", 15);
        update.put("perCustomerLimit", 2);
        JsonPath updated = json(adminToken()).body(update).put("/api/v1/admin/coupons/" + couponId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(0, new java.math.BigDecimal("15").compareTo(new java.math.BigDecimal(updated.getString("discountValue"))));
        assertEquals(2, updated.getInt("perCustomerLimit"));
        JsonPath reactivated = checkoutSummary(other.token(), otherAddress, "STANDARD", code);
        assertTrue(reactivated.getBoolean("couponApplied"));
        assertEqualsMoney("82.35", reactivated.get("couponDiscount")); // 15% of 549

        // coupon listing supports search
        JsonPath list = json(adminToken()).queryParam("q", code).get("/api/v1/admin/coupons")
                .then().statusCode(200).extract().jsonPath();
        assertEquals(1, list.getList("content").size());

        // delete removes it from active listings and checkout
        json(adminToken()).delete("/api/v1/admin/coupons/" + couponId).then().statusCode(204);
        json(adminToken()).get("/api/v1/admin/coupons/" + couponId).then().statusCode(404);
        JsonPath gone = checkoutSummary(other.token(), otherAddress, "STANDARD", code);
        assertFalse(gone.getBoolean("couponApplied"));
    }

    @Test
    void adminCanManageBannersAndShippingMethods() {
        // banner create -> appears publicly -> update -> delete
        String title = "Test Banner " + System.nanoTime();
        Map<String, Object> banner = new LinkedHashMap<>();
        banner.put("title", title);
        banner.put("subtitle", "Integration test banner");
        banner.put("imageUrl", "/images/demo/banner-hero-1.svg");
        banner.put("linkUrl", "/products?category=sarees");
        banner.put("ctaLabel", "Shop now");
        banner.put("position", "HERO");
        banner.put("sortOrder", 9);
        banner.put("active", true);
        JsonPath createdBanner = json(adminToken()).body(banner).post("/api/v1/admin/banners")
                .then().statusCode(201).extract().jsonPath();
        long bannerId = createdBanner.getLong("id");
        assertEquals("HERO", createdBanner.getString("position"));
        JsonPath publicBanners = given().accept("application/json").get("/api/v1/banners")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(publicBanners.getList("title").contains(title));

        banner.put("title", title + " updated");
        banner.put("active", false);
        JsonPath updatedBanner = json(adminToken()).body(banner).put("/api/v1/admin/banners/" + bannerId)
                .then().statusCode(200).extract().jsonPath();
        assertFalse(updatedBanner.getBoolean("active"));
        JsonPath publicAfter = given().accept("application/json").get("/api/v1/banners")
                .then().statusCode(200).extract().jsonPath();
        assertFalse(publicAfter.getList("title").contains(title + " updated"));
        json(adminToken()).delete("/api/v1/admin/banners/" + bannerId).then().statusCode(204);
        json(adminToken()).get("/api/v1/admin/banners").then().statusCode(200)
                .body("title", org.hamcrest.Matchers.not(hasItem(title + " updated")));

        // shipping method create -> visible via public endpoint -> update -> delete
        String code = "SAMEDAY" + String.valueOf(System.nanoTime()).substring(9);
        Map<String, Object> method = new LinkedHashMap<>();
        method.put("name", "Same Day");
        method.put("code", code);
        method.put("description", "Delivered today");
        method.put("baseCharge", "149.00");
        method.put("freeShippingThreshold", "5000.00");
        method.put("estimatedDaysMin", 0);
        method.put("estimatedDaysMax", 1);
        method.put("active", true);
        method.put("sortOrder", 5);
        JsonPath createdMethod = json(adminToken()).body(method).post("/api/v1/admin/shipping-methods")
                .then().statusCode(201).extract().jsonPath();
        long methodId = createdMethod.getLong("id");
        assertEquals(code, createdMethod.getString("code"));
        // duplicate code rejected
        json(adminToken()).body(method).post("/api/v1/admin/shipping-methods").then().statusCode(409);
        JsonPath methods = given().accept("application/json").queryParam("taxableAmount", 1000)
                .get("/api/v1/shipping-methods").then().statusCode(200).extract().jsonPath();
        Map<String, Object> option = methods.getList("$").stream().map(m -> (Map<String, Object>) m)
                .filter(m -> code.equals(m.get("code"))).findFirst().orElse(null);
        assertNotNull(option);
        assertEquals(0, new java.math.BigDecimal("149.00").compareTo(new java.math.BigDecimal(String.valueOf(option.get("effectiveCharge")))));

        method.put("baseCharge", "99.00");
        JsonPath updatedMethod = json(adminToken()).body(method).put("/api/v1/admin/shipping-methods/" + methodId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(0, new java.math.BigDecimal("99.00").compareTo(new java.math.BigDecimal(updatedMethod.getString("baseCharge"))));
        json(adminToken()).delete("/api/v1/admin/shipping-methods/" + methodId).then().statusCode(204);
        json(adminToken()).get("/api/v1/admin/shipping-methods").then().statusCode(200)
                .body("code", org.hamcrest.Matchers.not(hasItem(code)));
    }
}
