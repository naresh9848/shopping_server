package com.ecommerce.support;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Shared helpers for the REST integration tests. The test profile cleans and migrates
 * {@code ecommerce_test} and seeds the demo catalog (see {@code DemoDataSeeder}).
 */
@QuarkusTest
public abstract class ApiTestBase {

    public static final String ADMIN_EMAIL = "admin@vvboutique.local";
    public static final String ADMIN_PASSWORD = "Admin@12345";
    public static final String CUSTOMER_EMAIL = "customer@vvboutique.local";
    public static final String CUSTOMER_PASSWORD = "Customer@12345";
    public static final String MANAGER_EMAIL = "manager@vvboutique.local";
    public static final String MANAGER_PASSWORD = "Manager@12345";
    public static final String DELIVERY_EMAIL = "delivery@vvboutique.local";
    public static final String DELIVERY_PASSWORD = "Delivery@12345";

    public static final String KURTI_SLUG = "printed-cotton-kurti"; // MRP 799, selling 549, tax 5%
    public static final String LEHENGA_SLUG = "banarasi-silk-lehenga"; // MRP 4999, selling 3499, tax 18%
    public static final String CHUDIDAR_SLUG = "embroidered-chudidar-set"; // MRP 1799, selling 1299, tax 5%

    private static final AtomicInteger IP_SEQ = new AtomicInteger(1);
    private static final AtomicLong PHONE_SEQ = new AtomicLong(9100000001L);
    private static final AtomicInteger EMAIL_SEQ = new AtomicInteger(1);
    private static volatile String cachedAdminToken;
    private static volatile String cachedManagerToken;

    public record Auth(long userId, String email, String token, String refreshToken) {
    }

    public record Address(long id) {
    }

    protected static String uniqueIp() {
        int n = IP_SEQ.getAndIncrement();
        return "10." + ((n / 65536) % 250) + "." + ((n / 256) % 256) + "." + (n % 256 + 1);
    }

    protected static String uniqueEmail(String prefix) {
        return prefix + "-" + Instant.now().toEpochMilli() + "-" + EMAIL_SEQ.getAndIncrement() + "@example.com";
    }

    protected static String uniquePhone() {
        return String.valueOf(PHONE_SEQ.getAndIncrement());
    }

    /** JSON request with a unique client IP so the auth rate limiter never interferes across tests. */
    protected static RequestSpecification json() {
        return given().contentType(ContentType.JSON).accept(ContentType.JSON)
                .header("X-Forwarded-For", uniqueIp());
    }

    protected static RequestSpecification json(String token) {
        return json().header("Authorization", "Bearer " + token);
    }

    protected static String adminToken() {
        if (cachedAdminToken == null) {
            cachedAdminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD).token();
        }
        return cachedAdminToken;
    }

    protected static String managerToken() {
        if (cachedManagerToken == null) {
            cachedManagerToken = login(MANAGER_EMAIL, MANAGER_PASSWORD).token();
        }
        return cachedManagerToken;
    }

    protected static Auth login(String email, String password) {
        Response response = json()
                .body(Map.of("email", email, "password", password))
                .post("/api/v1/auth/login")
                .then().statusCode(200)
                .extract().response();
        JsonPath path = response.jsonPath();
        return new Auth(path.getLong("user.id"), path.getString("user.email"),
                path.getString("accessToken"), path.getString("refreshToken"));
    }

    protected static Auth registerCustomer() {
        String email = uniqueEmail("customer");
        Response response = json()
                .body(Map.of(
                        "fullName", "Test Customer",
                        "email", email,
                        "phone", uniquePhone(),
                        "password", "Test@12345",
                        "confirmPassword", "Test@12345"))
                .post("/api/v1/auth/register");
        if (response.statusCode() != 201) {
            throw new AssertionError("register failed with " + response.statusCode() + ": " + response.asString());
        }
        JsonPath path = response.jsonPath();
        return new Auth(path.getLong("user.id"), email, path.getString("accessToken"), path.getString("refreshToken"));
    }

    protected static Map<String, Object> addressPayload() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("label", "Home");
        body.put("fullName", "Test Customer");
        body.put("phone", uniquePhone());
        body.put("line1", "12 MG Road");
        body.put("line2", "Near Central Park");
        body.put("city", "Bengaluru");
        body.put("state", "Karnataka");
        body.put("postalCode", "560001");
        body.put("country", "India");
        body.put("defaultAddress", true);
        return body;
    }

    protected static long createAddress(String token) {
        Response response = json(token).body(addressPayload())
                .post("/api/v1/addresses")
                .then().statusCode(201).extract().response();
        return response.jsonPath().getLong("id");
    }

    protected static JsonPath productBySlug(String slug) {
        return given().accept(ContentType.JSON)
                .get("/api/v1/products/" + slug)
                .then().statusCode(200)
                .extract().jsonPath();
    }

    protected static long firstCategoryId() {
        List<Map<String, Object>> categories = given().accept(ContentType.JSON)
                .get("/api/v1/categories")
                .then().statusCode(200)
                .extract().jsonPath().getList("$");
        assertNotNull(categories);
        return ((Number) categories.get(0).get("id")).longValue();
    }

    /** Creates an ACTIVE product with a unique name/SKU and fixed price/tax/stock through the admin API. */
    @SuppressWarnings("unchecked")
    protected static long createProduct(String name, String price, String discountPrice, String taxPercent, int initialStock) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("sku", "TST-" + Instant.now().toEpochMilli() + "-" + EMAIL_SEQ.getAndIncrement());
        body.put("shortDescription", "Test product " + name);
        body.put("description", "Created by automated integration tests.");
        body.put("categoryId", firstCategoryId());
        body.put("price", price);
        body.put("discountPrice", discountPrice);
        body.put("taxPercentage", taxPercent);
        body.put("status", "ACTIVE");
        body.put("featured", false);
        body.put("lowStockThreshold", 2);
        body.put("initialStock", initialStock);
        Response response = json(adminToken()).body(body)
                .post("/api/v1/admin/products")
                .then().statusCode(201).extract().response();
        Map<String, Object> created = response.jsonPath().getMap("$");
        return ((Number) created.get("id")).longValue();
    }

    protected static long addToCart(String token, long productId, int quantity) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("productId", productId);
        body.put("quantity", quantity);
        Response response = json(token).body(body)
                .post("/api/v1/cart/items")
                .then().statusCode(200).extract().response();
        long itemId = response.jsonPath().getLong("items[0].id");
        assertNotNull(itemId);
        return itemId;
    }

    protected static JsonPath checkoutSummary(String token, long addressId, String shippingCode, String couponCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("addressId", addressId);
        body.put("shippingMethodCode", shippingCode);
        if (couponCode != null) {
            body.put("couponCode", couponCode);
        }
        return json(token).body(body)
                .post("/api/v1/checkout/summary")
                .then().statusCode(200)
                .extract().jsonPath();
    }

    protected static JsonPath placeCodOrder(String token, long addressId, String shippingCode, String couponCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("addressId", addressId);
        body.put("shippingMethodCode", shippingCode);
        body.put("paymentMethod", "COD");
        if (couponCode != null) {
            body.put("couponCode", couponCode);
        }
        return json(token).body(body)
                .post("/api/v1/checkout/place-order")
                .then().statusCode(201)
                .extract().jsonPath();
    }

    protected static JsonPath placeOnlineOrder(String token, long addressId, String shippingCode, String couponCode, String method) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("addressId", addressId);
        body.put("shippingMethodCode", shippingCode);
        body.put("paymentMethod", method);
        if (couponCode != null) {
            body.put("couponCode", couponCode);
        }
        return json(token).body(body)
                .post("/api/v1/checkout/place-order")
                .then().statusCode(201)
                .extract().jsonPath();
    }

    protected static void assertEqualsMoney(String expected, Object actual) {
        assertNotNull(actual, "expected money value " + expected);
        assertEquals(0, new java.math.BigDecimal(expected).compareTo(new java.math.BigDecimal(actual.toString())),
                "expected " + expected + " but was " + actual);
    }
}
