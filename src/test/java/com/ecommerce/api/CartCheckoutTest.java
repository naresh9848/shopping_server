package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class CartCheckoutTest extends ApiTestBase {

    private static io.restassured.specification.RequestSpecification guest(String guestToken) {
        return given().contentType(ContentType.JSON).accept(ContentType.JSON)
                .header("X-Forwarded-For", uniqueIp()).header("X-Guest-Token", guestToken);
    }

    @Test
    void guestCartLifecycleAndMergeOnLogin() {
        String guestToken = given().accept(ContentType.JSON).get("/api/v1/cart")
                .then().statusCode(200).extract().jsonPath().getString("guestToken");
        assertNotNull(guestToken);
        assertTrue(guestToken.length() >= 24);

        long productId = productBySlug(KURTI_SLUG).getLong("id");
        JsonPath added = guest(guestToken).body(Map.of("productId", productId, "quantity", 1))
                .post("/api/v1/cart/items").then().statusCode(200).extract().jsonPath();
        assertEquals(1, added.getInt("totalItems"));
        long itemId = added.getLong("items[0].id");
        assertEqualsMoney("549.00", added.get("items[0].unitPrice"));

        // adding the same variant again accumulates quantity
        JsonPath again = guest(guestToken).body(Map.of("productId", productId, "quantity", 1))
                .post("/api/v1/cart/items").then().statusCode(200).extract().jsonPath();
        assertEquals(2, again.getInt("totalItems"));
        assertEquals(1, again.getList("items").size());

        // update quantity
        JsonPath updated = guest(guestToken).body(Map.of("quantity", 3))
                .put("/api/v1/cart/items/" + itemId).then().statusCode(200).extract().jsonPath();
        assertEquals(3, updated.getInt("totalItems"));
        assertEqualsMoney("2397.00", updated.get("productTotal")); // 3 x MRP 799
        assertEqualsMoney("1647.00", updated.get("subtotal")); // 3 x selling price 549

        // too high quantity rejected
        guest(guestToken).body(Map.of("quantity", 500)).put("/api/v1/cart/items/" + itemId)
                .then().statusCode(400);
        // invalid product and unknown item
        guest(guestToken).body(Map.of("productId", 999999, "quantity", 1))
                .post("/api/v1/cart/items").then().statusCode(404);
        guest(guestToken).body(Map.of("quantity", 1)).put("/api/v1/cart/items/999999")
                .then().statusCode(404);

        // register while carrying the guest token -> cart is merged into the new account
        String email = uniqueEmail("merge");
        Response registered = json().header("X-Guest-Token", guestToken)
                .body(Map.of("fullName", "Merge User", "email", email, "phone", uniquePhone(),
                        "password", "Test@12345", "confirmPassword", "Test@12345"))
                .post("/api/v1/auth/register").then().statusCode(201).extract().response();
        String token = registered.jsonPath().getString("accessToken");
        JsonPath merged = json(token).get("/api/v1/cart").then().statusCode(200).extract().jsonPath();
        assertEquals(3, merged.getInt("totalItems"));
        assertEquals(1, merged.getList("items").size());

        // the old guest token no longer references an existing cart
        JsonPath freshGuest = guest(guestToken).get("/api/v1/cart").then().statusCode(200).extract().jsonPath();
        assertEquals(0, freshGuest.getList("items").size());

        // add another product, remove one line, clear the cart
        long chudidarId = productBySlug(CHUDIDAR_SLUG).getLong("id");
        JsonPath twoItems = json(token).body(Map.of("productId", chudidarId, "quantity", 1))
                .post("/api/v1/cart/items").then().statusCode(200).extract().jsonPath();
        assertEquals(2, twoItems.getList("items").size());
        assertEquals(4, twoItems.getInt("totalItems"));
        long chudidarItemId = twoItems.getLong("items[1].id");
        JsonPath afterRemove = json(token).delete("/api/v1/cart/items/" + chudidarItemId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(1, afterRemove.getList("items").size());
        JsonPath cleared = json(token).delete("/api/v1/cart").then().statusCode(200).extract().jsonPath();
        assertEquals(0, cleared.getList("items").size());

        // guest cart -> login merge for an existing account
        Auth existing = registerCustomer();
        String guestToken2 = given().accept(ContentType.JSON).get("/api/v1/cart")
                .then().statusCode(200).extract().jsonPath().getString("guestToken");
        guest(guestToken2).body(Map.of("productId", chudidarId, "quantity", 2))
                .post("/api/v1/cart/items").then().statusCode(200);
        Response loginResp = json().header("X-Guest-Token", guestToken2)
                .body(Map.of("email", existing.email(), "password", "Test@12345"))
                .post("/api/v1/auth/login").then().statusCode(200).extract().response();
        String existingToken = loginResp.jsonPath().getString("accessToken");
        assertNotEquals(existing.token(), existingToken);
        JsonPath loginCart = json(existingToken).get("/api/v1/cart").then().statusCode(200).extract().jsonPath();
        assertEquals(2, loginCart.getInt("totalItems"));
    }

    @Test
    void checkoutSummaryAppliesCouponsWithExactPricing() {
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        long kurtiId = productBySlug(KURTI_SLUG).getLong("id");
        long lehengaId = productBySlug(LEHENGA_SLUG).getLong("id");

        // 2 x kurti: MRP 1598, selling 1098, product discount 500
        long kurtiItemId = addToCart(auth.token(), kurtiId, 2);
        JsonPath summary = checkoutSummary(auth.token(), addressId, "STANDARD", "WELCOME10");
        assertEquals(2, summary.getInt("totalItems"));
        assertEqualsMoney("1598.00", summary.get("productTotal"));
        assertEqualsMoney("500.00", summary.get("productDiscount"));
        assertEqualsMoney("1098.00", summary.get("subtotal"));
        assertTrue(summary.getBoolean("couponApplied"));
        assertEquals("WELCOME10", summary.getString("couponCode"));
        assertEqualsMoney("109.80", summary.get("couponDiscount"));
        assertEqualsMoney("988.20", summary.get("taxableAmount"));
        assertEqualsMoney("49.41", summary.get("taxAmount"));
        assertEqualsMoney("0.00", summary.get("shippingAmount")); // free above 499 after discount
        assertEqualsMoney("1037.61", summary.get("grandTotal"));
        assertEquals("STANDARD", summary.getString("shippingMethodCode"));
        assertNotNull(summary.getString("estimatedDeliveryDate"));
        assertTrue(summary.getList("shippingMethods").size() >= 2);
        assertTrue(summary.getList("warnings").isEmpty());

        // Coupon below its minimum order value is not applied but does not fail the summary
        json(auth.token()).body(Map.of("quantity", 1)).put("/api/v1/cart/items/" + kurtiItemId)
                .then().statusCode(200);
        JsonPath belowMin = checkoutSummary(auth.token(), addressId, "STANDARD", "WELCOME10");
        assertFalse(belowMin.getBoolean("couponApplied"));
        assertEqualsMoney("0.00", belowMin.get("couponDiscount"));
        assertEqualsMoney("549.00", belowMin.get("subtotal"));
        assertEqualsMoney("27.45", belowMin.get("taxAmount")); // 5% of 549
        assertEqualsMoney("0.00", belowMin.get("shippingAmount"));
        assertEqualsMoney("576.45", belowMin.get("grandTotal"));
        assertFalse(belowMin.getList("warnings").isEmpty());

        // Unknown coupon is reported as a warning
        JsonPath unknown = checkoutSummary(auth.token(), addressId, "STANDARD", "NOPE123");
        assertFalse(unknown.getBoolean("couponApplied"));
        assertEqualsMoney("0.00", unknown.get("couponDiscount"));
        assertTrue(unknown.getString("couponMessage").toLowerCase().contains("invalid") || !unknown.getList("warnings").isEmpty());

        // FESTIVE5 is restricted to lehengas: kurti alone is not eligible
        JsonPath restricted = checkoutSummary(auth.token(), addressId, "STANDARD", "FESTIVE5");
        assertFalse(restricted.getBoolean("couponApplied"));
        assertEqualsMoney("0.00", restricted.get("couponDiscount"));

        // Replace kurti with one lehenga: selling 3499, coupon 5% = 174.95, tax 18% of 3324.05 = 598.33
        json(auth.token()).delete("/api/v1/cart/items/" + kurtiItemId).then().statusCode(200);
        addToCart(auth.token(), lehengaId, 1);
        JsonPath festive = checkoutSummary(auth.token(), addressId, "STANDARD", "FESTIVE5");
        assertTrue(festive.getBoolean("couponApplied"));
        assertEqualsMoney("1500.00", festive.get("productDiscount"));
        assertEqualsMoney("174.95", festive.get("couponDiscount"));
        assertEqualsMoney("3324.05", festive.get("taxableAmount"));
        assertEqualsMoney("598.33", festive.get("taxAmount"));
        assertEqualsMoney("0.00", festive.get("shippingAmount"));
        assertEqualsMoney("3922.38", festive.get("grandTotal"));

        // FLAT200 needs 1499+ and is a fixed ₹200 discount
        JsonPath flat = checkoutSummary(auth.token(), addressId, "EXPRESS", "FLAT200");
        assertTrue(flat.getBoolean("couponApplied"));
        assertEqualsMoney("200.00", flat.get("couponDiscount"));
        assertEqualsMoney("0.00", flat.get("shippingAmount")); // express free above 1999
        assertEqualsMoney("1500.00", flat.get("productDiscount")); // MRP 4999 - selling 3499
        // Verify total consistency for a multi-discount calculation
        java.math.BigDecimal taxable = new java.math.BigDecimal(flat.getString("taxableAmount"));
        java.math.BigDecimal tax = new java.math.BigDecimal(flat.getString("taxAmount"));
        java.math.BigDecimal shipping = new java.math.BigDecimal(flat.getString("shippingAmount"));
        java.math.BigDecimal grand = new java.math.BigDecimal(flat.getString("grandTotal"));
        assertEquals(0, taxable.add(tax).add(shipping).compareTo(grand));
        assertEquals("EXPRESS", flat.getString("shippingMethodCode"));

        // Express shipping applies when under the free threshold: 1 x kurti 549 + 99 shipping
        json(auth.token()).delete("/api/v1/cart").then().statusCode(200);
        addToCart(auth.token(), kurtiId, 1);
        JsonPath express = checkoutSummary(auth.token(), addressId, "EXPRESS", null);
        assertEqualsMoney("99.00", express.get("shippingAmount"));
        assertEqualsMoney("549.00", express.get("subtotal"));
        assertEqualsMoney("27.45", express.get("taxAmount"));
        assertEqualsMoney("675.45", express.get("grandTotal"));

        // Shipping method options reflect the free-shipping threshold
        JsonPath methods = given().accept(ContentType.JSON).queryParam("taxableAmount", 300)
                .get("/api/v1/shipping-methods").then().statusCode(200).extract().jsonPath();
        assertTrue(methods.getList("$").stream().anyMatch(m -> ((Map<?, ?>) m).get("code").equals("STANDARD")
                && new java.math.BigDecimal(((Map<?, ?>) m).get("effectiveCharge").toString()).compareTo(new java.math.BigDecimal("49")) == 0));
    }

    @Test
    void placeCodOrderUpdatesStockAndCancelRestoresIt() {
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        long chudidarId = productBySlug(CHUDIDAR_SLUG).getLong("id");
        JsonPath before = productBySlug(CHUDIDAR_SLUG);
        int stockBefore = before.getInt("availableStock");
        int soldBefore = before.getInt("soldStock");

        addToCart(auth.token(), chudidarId, 2);
        JsonPath placed = placeCodOrder(auth.token(), addressId, "STANDARD", "FLAT200");
        long orderId = placed.getLong("orderId");
        String orderNumber = placed.getString("orderNumber");
        assertTrue(orderNumber.startsWith("ORD-"));
        assertEquals("CONFIRMED", placed.getString("status"));
        assertEquals("PENDING", placed.getString("paymentStatus"));
        assertEquals("COD", placed.getString("paymentMethod"));
        assertFalse(placed.getBoolean("requiresPayment"));
        // selling 2598, FLAT200 = 200, taxable 2398, tax 5% = 119.90, shipping free, grand 2517.90
        assertEqualsMoney("2517.90", placed.get("grandTotal"));

        // stock updated, cart cleared
        JsonPath after = productBySlug(CHUDIDAR_SLUG);
        assertEquals(stockBefore - 2, after.getInt("availableStock"));
        assertEquals(soldBefore + 2, after.getInt("soldStock"));
        JsonPath cart = json(auth.token()).get("/api/v1/cart").then().statusCode(200).extract().jsonPath();
        assertEquals(0, cart.getList("items").size());

        JsonPath detail = json(auth.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(orderNumber, detail.getString("orderNumber"));
        assertEquals("CONFIRMED", detail.getString("status"));
        assertEquals(1, detail.getList("items").size());
        assertEquals(2, detail.getInt("items[0].quantity"));
        assertTrue(detail.getBoolean("cancellable"));
        assertFalse(detail.getBoolean("returnable"));
        assertEquals("PENDING", detail.getString("shipment.status"));

        JsonPath tracking = json(auth.token()).get("/api/v1/orders/" + orderId + "/tracking")
                .then().statusCode(200).extract().jsonPath();
        assertEquals(orderNumber, tracking.getString("orderNumber"));
        assertTrue(tracking.getList("events").size() >= 1);

        JsonPath list = json(auth.token()).queryParam("status", "CONFIRMED").get("/api/v1/orders")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(list.getList("content.id").stream().anyMatch(id -> ((Number) id).longValue() == orderId));

        // invoice PDF for owner and admin
        Response pdf = given().header("Authorization", "Bearer " + auth.token()).accept("application/pdf")
                .get("/api/v1/orders/" + orderId + "/invoice")
                .then().statusCode(200).contentType("application/pdf").extract().response();
        byte[] pdfBytes = pdf.asByteArray();
        assertTrue(pdfBytes.length > 500);
        assertEquals('%', (char) pdfBytes[0]);
        assertEquals('P', (char) pdfBytes[1]);
        assertEquals('D', (char) pdfBytes[2]);
        assertEquals('F', (char) pdfBytes[3]);
        assertTrue(pdf.header("Content-Disposition").contains("invoice-" + orderNumber + ".pdf"));
        given().header("Authorization", "Bearer " + adminToken()).accept("application/pdf")
                .get("/api/v1/admin/orders/" + orderId + "/invoice")
                .then().statusCode(200).contentType("application/pdf");

        // another customer cannot read the order or download its invoice
        Auth other = registerCustomer();
        json(other.token()).get("/api/v1/orders/" + orderId).then().statusCode(404);
        given().header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + other.token()).accept("application/pdf")
                .get("/api/v1/orders/" + orderId + "/invoice").then().statusCode(404);

        // cancelling restores stock and marks the order cancelled
        JsonPath cancelled = json(auth.token()).body(Map.of("reason", "Ordered by mistake"))
                .post("/api/v1/orders/" + orderId + "/cancel").then().statusCode(200).extract().jsonPath();
        assertEquals("CANCELLED", cancelled.getString("status"));
        assertEquals("Ordered by mistake", cancelled.getString("cancelReason"));
        JsonPath afterCancel = productBySlug(CHUDIDAR_SLUG);
        assertEquals(stockBefore, afterCancel.getInt("availableStock"));
        // cancelling twice is rejected
        json(auth.token()).body(Map.of("reason", "Again"))
                .post("/api/v1/orders/" + orderId + "/cancel").then().statusCode(409);
        // cannot return a cancelled order
        json(auth.token()).body(Map.of("reason", "Damaged item", "description", "x"))
                .post("/api/v1/orders/" + orderId + "/return").then().statusCode(409);
        // cancel validation: reason required
        json(auth.token()).body(Map.of("reason", "")).post("/api/v1/orders/" + orderId + "/cancel")
                .then().statusCode(400);
    }

    @Test
    void orderRejectedWhenStockRunsOutBetweenCarts() {
        Auth first = registerCustomer();
        Auth second = registerCustomer();
        long firstAddress = createAddress(first.token());
        long secondAddress = createAddress(second.token());
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        long productId = createProduct("Scarce Item " + suffix, "500.00", "400.00", "10", 1);

        addToCart(first.token(), productId, 1);
        addToCart(second.token(), productId, 1);
        JsonPath firstOrder = placeCodOrder(first.token(), firstAddress, "STANDARD", null);
        // selling 400 + 10% tax 40 + standard shipping 49 (below the 499 free-shipping threshold) = 489
        assertEqualsMoney("489.00", firstOrder.get("grandTotal"));

        // second customer can't check out anymore
        json(second.token()).body(Map.of("addressId", secondAddress, "shippingMethodCode", "STANDARD", "paymentMethod", "COD"))
                .post("/api/v1/checkout/place-order").then().statusCode(409);
        JsonPath summary = json(second.token()).body(Map.of("addressId", secondAddress, "shippingMethodCode", "STANDARD"))
                .post("/api/v1/checkout/summary").then().statusCode(200).extract().jsonPath();
        assertFalse(summary.getList("warnings").isEmpty());
        assertEquals(0, ((Number) summary.getList("items.availableStock").get(0)).intValue());
    }

    @Test
    void cashOnDeliveryValidationAndEmptyCart() {
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        // empty cart cannot be checked out
        json(auth.token()).body(Map.of("addressId", addressId, "shippingMethodCode", "STANDARD", "paymentMethod", "COD"))
                .post("/api/v1/checkout/place-order").then().statusCode(400);
        // missing address fails validation
        json(auth.token()).body(Map.of("shippingMethodCode", "STANDARD", "paymentMethod", "COD"))
                .post("/api/v1/checkout/place-order").then().statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
        // unknown address id fails
        long kurtiId = productBySlug(KURTI_SLUG).getLong("id");
        addToCart(auth.token(), kurtiId, 1);
        json(auth.token()).body(Map.of("addressId", 999999, "shippingMethodCode", "STANDARD", "paymentMethod", "COD"))
                .post("/api/v1/checkout/place-order").then().statusCode(org.hamcrest.Matchers.anyOf(equalTo(400), equalTo(404)));
        // unknown shipping method fails
        json(auth.token()).body(Map.of("addressId", addressId, "shippingMethodCode", "TELEPORT", "paymentMethod", "COD"))
                .post("/api/v1/checkout/place-order").then().statusCode(org.hamcrest.Matchers.anyOf(equalTo(400), equalTo(404)));
        // invalid coupon at placement is rejected explicitly (unlike the advisory summary)
        json(auth.token()).body(Map.of("addressId", addressId, "shippingMethodCode", "STANDARD", "paymentMethod", "COD", "couponCode", "NOPE123"))
                .post("/api/v1/checkout/place-order").then().statusCode(400)
                .body("code", equalTo("COUPON_INVALID"));
        // cart still intact after failed attempts
        JsonPath cart = json(auth.token()).get("/api/v1/cart").then().statusCode(200).extract().jsonPath();
        assertEquals(1, cart.getInt("totalItems"));
        assertTrue(cart.getList("items").size() > 0);
        // a failed place-order must not consume stock
        assertTrue(productBySlug(KURTI_SLUG).getInt("availableStock") > 0);
    }
}
