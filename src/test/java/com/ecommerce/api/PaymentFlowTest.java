package com.ecommerce.api;

import com.ecommerce.entity.Order;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.service.OrderService;
import com.ecommerce.support.ApiTestBase;
import com.ecommerce.util.Hashing;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class PaymentFlowTest extends ApiTestBase {

    private static final String WEBHOOK_SECRET = "test_razorpay_webhook_secret";

    @Inject
    OrderService orderService;

    @Inject
    OrderRepository orderRepository;

    private record OnlineOrder(Auth auth, long addressId, long orderId, String orderNumber, JsonPath placed) {
    }

    private OnlineOrder placeOnlineLehengaOrder(String coupon) {
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        long lehengaId = productBySlug(LEHENGA_SLUG).getLong("id");
        addToCart(auth.token(), lehengaId, 1);
        JsonPath placed = placeOnlineOrder(auth.token(), addressId, "STANDARD", coupon, "UPI");
        return new OnlineOrder(auth, addressId, placed.getLong("orderId"), placed.getString("orderNumber"), placed);
    }

    @Test
    void onlinePaymentHappyPath() {
        OnlineOrder order = placeOnlineLehengaOrder(null);
        assertEquals("PENDING", order.placed().getString("status"));
        assertEquals("PENDING", order.placed().getString("paymentStatus"));
        assertEquals("UPI", order.placed().getString("paymentMethod"));
        assertTrue(order.placed().getBoolean("requiresPayment"));
        // lehenga selling 3499 + 18% tax 629.82, free standard shipping
        assertEqualsMoney("4128.82", order.placed().get("grandTotal"));

        JsonPath detailBefore = json(order.auth().token()).get("/api/v1/orders/" + order.orderId())
                .then().statusCode(200).extract().jsonPath();
        assertTrue(detailBefore.getBoolean("canPayNow"));
        assertEquals(1, detailBefore.getList("payments").size());
        assertEquals("CREATED", detailBefore.getList("payments.status").get(0));

        // stock was reserved, not sold
        JsonPath inventoryBefore = json(adminToken()).get("/api/v1/admin/products/" + productBySlug(LEHENGA_SLUG).getLong("id"))
                .then().statusCode(200).extract().jsonPath();
        int reservedBefore = inventoryBefore.getInt("reservedStock");
        assertTrue(reservedBefore >= 1);

        // create payment (idempotent reuse while pending)
        JsonPath init = json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();
        assertTrue(init.getBoolean("mock"));
        assertNotNull(init.getString("gatewayOrderId"));
        assertNotNull(init.getString("mockPaymentId"));
        assertNotNull(init.getString("mockSignature"));
        assertEquals("PENDING", init.getString("status"));
        assertEqualsMoney("4128.82", init.get("amount"));
        JsonPath initAgain = json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();
        assertEquals(init.getString("gatewayOrderId"), initAgain.getString("gatewayOrderId"));
        assertNotNull(initAgain.getString("mockPaymentId"));
        assertNotNull(initAgain.getString("mockSignature"));
        assertEquals("PENDING", initAgain.getString("status"));

        // a different user may not pay for someone else's order
        Auth intruder = registerCustomer();
        json(intruder.token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(404);

        // invalid signature is rejected
        json(order.auth().token()).body(Map.of(
                        "razorpayOrderId", init.getString("gatewayOrderId"),
                        "razorpayPaymentId", init.getString("mockPaymentId"),
                        "razorpaySignature", "invalid-signature",
                        "method", "UPI"))
                .post("/api/v1/payments/verify").then().statusCode(400)
                .body("code", equalTo("INVALID_PAYMENT_SIGNATURE"));

        // valid signature confirms order and payment
        JsonPath verified = json(order.auth().token()).body(Map.of(
                        "razorpayOrderId", init.getString("gatewayOrderId"),
                        "razorpayPaymentId", init.getString("mockPaymentId"),
                        "razorpaySignature", init.getString("mockSignature"),
                        "method", "UPI"))
                .post("/api/v1/payments/verify").then().statusCode(200).extract().jsonPath();
        assertEquals("SUCCESS", verified.getString("paymentStatus"));
        assertEquals("PAID", verified.getString("orderPaymentStatus"));
        assertEquals("CONFIRMED", verified.getString("orderStatus"));

        JsonPath detailAfter = json(order.auth().token()).get("/api/v1/orders/" + order.orderId())
                .then().statusCode(200).extract().jsonPath();
        assertEquals("CONFIRMED", detailAfter.getString("status"));
        assertEquals("PAID", detailAfter.getString("paymentStatus"));
        assertEquals(init.getString("mockPaymentId"), detailAfter.getString("payments[0].gatewayPaymentId"));
        assertNotNull(detailAfter.get("shipment"));
        assertEquals("PENDING", detailAfter.getString("shipment.status"));

        // verifying again is idempotent
        JsonPath reverify = json(order.auth().token()).body(Map.of(
                        "razorpayOrderId", init.getString("gatewayOrderId"),
                        "razorpayPaymentId", init.getString("mockPaymentId"),
                        "razorpaySignature", init.getString("mockSignature"),
                        "method", "UPI"))
                .post("/api/v1/payments/verify").then().statusCode(200).extract().jsonPath();
        assertEquals("PAID", reverify.getString("orderPaymentStatus"));

        // payment create on a paid order is rejected
        json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(409)
                .body("code", equalTo("ALREADY_PAID"));

        // reserved stock returned, sold stock incremented
        JsonPath after = productBySlug(LEHENGA_SLUG);
        assertTrue(after.getInt("soldStock") >= 1);
        assertEquals(reservedBefore - 1, json(adminToken()).get("/api/v1/admin/products/" + after.getLong("id"))
                .then().statusCode(200).extract().jsonPath().getInt("reservedStock"));
    }

    @Test
    void paymentFailureAllowsRetryWithNewGatewayOrder() {
        OnlineOrder order = placeOnlineLehengaOrder(null);
        JsonPath init = json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();

        JsonPath failed = json(order.auth().token()).body(Map.of(
                        "razorpayOrderId", init.getString("gatewayOrderId"),
                        "razorpayPaymentId", init.getString("mockPaymentId"),
                        "reason", "Insufficient funds"))
                .post("/api/v1/payments/failed").then().statusCode(200).extract().jsonPath();
        assertEquals("FAILED", failed.getString("paymentStatus"));
        assertEquals("PENDING", failed.getString("orderPaymentStatus"));

        // failed attempt does not confirm the order and releases nothing yet
        JsonPath detail = json(order.auth().token()).get("/api/v1/orders/" + order.orderId())
                .then().statusCode(200).extract().jsonPath();
        assertEquals("PENDING", detail.getString("status"));

        // retry creates a fresh payment attempt with a new gateway order
        JsonPath retry = json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();
        assertNotEquals(init.getString("gatewayOrderId"), retry.getString("gatewayOrderId"));
        assertTrue(retry.getLong("paymentId") > init.getLong("paymentId"));

        // a bogus signature on the old attempt is rejected; the new attempt pays the order
        json(order.auth().token()).body(Map.of(
                        "razorpayOrderId", init.getString("gatewayOrderId"),
                        "razorpayPaymentId", init.getString("mockPaymentId"),
                        "razorpaySignature", "invalid",
                        "method", "CREDIT_CARD"))
                .post("/api/v1/payments/verify").then().statusCode(400);
        JsonPath verified = json(order.auth().token()).body(Map.of(
                        "razorpayOrderId", retry.getString("gatewayOrderId"),
                        "razorpayPaymentId", retry.getString("mockPaymentId"),
                        "razorpaySignature", retry.getString("mockSignature"),
                        "method", "CREDIT_CARD"))
                .post("/api/v1/payments/verify").then().statusCode(200).extract().jsonPath();
        assertEquals("PAID", verified.getString("orderPaymentStatus"));
        JsonPath finalDetail = json(order.auth().token()).get("/api/v1/orders/" + order.orderId())
                .then().statusCode(200).extract().jsonPath();
        assertEquals(2, finalDetail.getList("payments").size());
    }

    @Test
    void webhookCaptureIsVerifiedAndIdempotent() {
        OnlineOrder order = placeOnlineLehengaOrder(null);
        JsonPath init = json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();
        String gatewayOrderId = init.getString("gatewayOrderId");
        long paise = new BigDecimal(order.placed().getString("grandTotal")).movePointRight(2).longValueExact();

        String rawBody = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{"
                + "\"id\":\"pay_webhook_test_1\",\"order_id\":\"" + gatewayOrderId + "\",\"amount\":" + paise
                + ",\"method\":\"card\",\"status\":\"captured\"}}}}";
        String signature = Hashing.hmacSha256Hex(rawBody, WEBHOOK_SECRET);

        // missing / invalid signature
        given().contentType("application/json").body(rawBody).post("/api/v1/payments/webhook")
                .then().statusCode(401).body("code", equalTo("INVALID_WEBHOOK_SIGNATURE"));
        given().contentType("application/json").header("X-Razorpay-Signature", "bad-signature")
                .body(rawBody).post("/api/v1/payments/webhook")
                .then().statusCode(401);

        // signed webhook processes the capture
        Response ok = given().contentType("application/json")
                .header("X-Razorpay-Signature", signature)
                .header("X-Razorpay-Event-Id", "evt_test_capture_1")
                .body(rawBody).post("/api/v1/payments/webhook");
        assertEquals(200, ok.statusCode());
        assertEquals("Payment captured", ok.jsonPath().getString("outcome"));

        JsonPath detail = json(order.auth().token()).get("/api/v1/orders/" + order.orderId())
                .then().statusCode(200).extract().jsonPath();
        assertEquals("CONFIRMED", detail.getString("status"));
        assertEquals("PAID", detail.getString("paymentStatus"));
        assertEquals("pay_webhook_test_1", detail.getString("payments[0].gatewayPaymentId"));

        // replay with the same event id is ignored
        Response replay = given().contentType("application/json")
                .header("X-Razorpay-Signature", signature)
                .header("X-Razorpay-Event-Id", "evt_test_capture_1")
                .body(rawBody).post("/api/v1/payments/webhook");
        assertEquals(200, replay.statusCode());
        assertEquals("Event already processed", replay.jsonPath().getString("outcome"));

        // unknown events are acknowledged without side effects
        String unknownBody = "{\"event\":\"customer.created\",\"payload\":{}}";
        given().contentType("application/json")
                .header("X-Razorpay-Signature", Hashing.hmacSha256Hex(unknownBody, WEBHOOK_SECRET))
                .body(unknownBody).post("/api/v1/payments/webhook")
                .then().statusCode(200).body("outcome", org.hamcrest.Matchers.startsWith("Event ignored"));
    }

    @Test
    void webhookRejectsAmountMismatch() {
        OnlineOrder order = placeOnlineLehengaOrder(null);
        JsonPath init = json(order.auth().token()).body(Map.of("orderId", order.orderId()))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();
        String rawBody = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{"
                + "\"id\":\"pay_webhook_mismatch_1\",\"order_id\":\"" + init.getString("gatewayOrderId")
                + "\",\"amount\":1,\"method\":\"card\",\"status\":\"captured\"}}}}";
        Response response = given().contentType("application/json")
                .header("X-Razorpay-Signature", Hashing.hmacSha256Hex(rawBody, WEBHOOK_SECRET))
                .header("X-Razorpay-Event-Id", "evt_test_mismatch_1")
                .body(rawBody).post("/api/v1/payments/webhook");
        assertEquals(200, response.statusCode());
        assertEquals("Amount mismatch", response.jsonPath().getString("outcome"));
        JsonPath detail = json(order.auth().token()).get("/api/v1/orders/" + order.orderId())
                .then().statusCode(200).extract().jsonPath();
        assertEquals("PENDING", detail.getString("status"));
        assertEquals("PENDING", detail.getString("paymentStatus"));
    }

    @Test
    void cancelPendingOnlineOrderReleasesStockAndCouponUsage() {
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        long productId = createProduct("Cancelable Item " + suffix, "1200.00", "1000.00", "10", 10);
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        addToCart(auth.token(), productId, 1);

        JsonPath summary = checkoutSummary(auth.token(), addressId, "STANDARD", "WELCOME10");
        assertTrue(summary.getBoolean("couponApplied"));
        JsonPath placed = placeOnlineOrder(auth.token(), addressId, "STANDARD", "WELCOME10", "CREDIT_CARD");
        long orderId = placed.getLong("orderId");
        assertEqualsMoney("990.00", placed.get("grandTotal")); // 1000 - 100 coupon + 10% tax 90, shipping free

        // stock reserved
        JsonPath adminDetail = json(adminToken()).get("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(9, adminDetail.getInt("availableStock"));
        assertEquals(1, adminDetail.getInt("reservedStock"));

        // coupon can't be used a second time while the first order is open
        Auth sameUserCart = login(auth.email(), "Test@12345"); // fresh token
        long otherProduct = createProduct("Second Item " + suffix, "1500.00", "1500.00", "0", 5);
        addToCart(sameUserCart.token(), otherProduct, 1);
        JsonPath blockedCoupon = checkoutSummary(sameUserCart.token(), addressId, "STANDARD", "WELCOME10");
        // Per-customer limit reached (order holds the usage)
        assertFalse(blockedCoupon.getBoolean("couponApplied"));

        // user cancels the pending order
        JsonPath cancelled = json(auth.token()).body(Map.of("reason", "Changed my mind"))
                .post("/api/v1/orders/" + orderId + "/cancel").then().statusCode(200).extract().jsonPath();
        assertEquals("CANCELLED", cancelled.getString("status"));
        JsonPath afterCancel = json(adminToken()).get("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(10, afterCancel.getInt("availableStock"));
        assertEquals(0, afterCancel.getInt("reservedStock"));
        assertTrue(afterCancel.getInt("soldStock") == 0);

        // coupon usage was released, so it can be applied again
        json(auth.token()).delete("/api/v1/cart").then().statusCode(200);
        addToCart(auth.token(), productId, 1);
        JsonPath retrySummary = checkoutSummary(auth.token(), addressId, "STANDARD", "WELCOME10");
        assertTrue(retrySummary.getBoolean("couponApplied"));
        assertEqualsMoney("100.00", retrySummary.get("couponDiscount"));
    }

    @Test
    void expiredPendingOrderIsCancelledAndStockRestored() {
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        long productId = createProduct("Expiring Item " + suffix, "800.00", "700.00", "5", 4);
        Auth auth = registerCustomer();
        long addressId = createAddress(auth.token());
        addToCart(auth.token(), productId, 2);
        JsonPath placed = placeOnlineOrder(auth.token(), addressId, "STANDARD", null, "UPI");
        long orderId = placed.getLong("orderId");

        JsonPath reserved = json(adminToken()).get("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(2, reserved.getInt("availableStock"));
        assertEquals(2, reserved.getInt("reservedStock"));

        // move the payment window into the past and invoke the expiry job
        QuarkusTransaction.requiringNew().run(() -> {
            Order order = orderRepository.findById(orderId);
            order.paymentExpiresAt = Instant.now().minusSeconds(60);
        });
        orderService.expireOrderIfPending(orderId);

        JsonPath restored = json(adminToken()).get("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(4, restored.getInt("availableStock"));
        assertEquals(0, restored.getInt("reservedStock"));
        JsonPath detail = json(auth.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("CANCELLED", detail.getString("status"));
        assertTrue(detail.getString("cancelReason").toLowerCase().contains("expired"));
        // paying an expired order is rejected
        json(auth.token()).body(Map.of("orderId", orderId))
                .post("/api/v1/payments/create").then().statusCode(409);
        // invoking expiry again is a no-op (order is no longer PENDING)
        orderService.expireOrderIfPending(orderId);
        JsonPath stillCancelled = json(auth.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("CANCELLED", stillCancelled.getString("status"));
        assertEquals(4, json(adminToken()).get("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath().getInt("availableStock"));
    }
}
