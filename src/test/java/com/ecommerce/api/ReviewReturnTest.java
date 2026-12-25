package com.ecommerce.api;

import com.ecommerce.entity.Order;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.support.ApiTestBase;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class ReviewReturnTest extends ApiTestBase {

    @Inject
    OrderRepository orderRepository;

    private static void deliverOrder(long orderId) {
        String token = adminToken();
        json(token).body(Map.of("status", "PROCESSING", "note", "Packing"))
                .put("/api/v1/admin/orders/" + orderId + "/status").then().statusCode(200);
        json(token).body(Map.of("carrier", "BlueDart", "trackingNumber", "TRK" + System.nanoTime()))
                .post("/api/v1/admin/orders/" + orderId + "/ship").then().statusCode(200);
        json(token).body(Map.of("status", "OUT_FOR_DELIVERY", "location", "Bengaluru", "remarks", "Out for delivery"))
                .put("/api/v1/admin/shipments/order/" + orderId + "/status").then().statusCode(200);
        json(token).body(Map.of("status", "DELIVERED", "location", "Bengaluru", "remarks", "Delivered"))
                .put("/api/v1/admin/shipments/order/" + orderId + "/status").then().statusCode(200);
    }

    private static JsonPath placeAndPayOnline(Auth customer, long addressId, long productId, int quantity) {
        addToCart(customer.token(), productId, quantity);
        JsonPath placed = placeOnlineOrder(customer.token(), addressId, "STANDARD", null, "CREDIT_CARD");
        long orderId = placed.getLong("orderId");
        JsonPath init = json(customer.token()).body(Map.of("orderId", orderId))
                .post("/api/v1/payments/create").then().statusCode(200).extract().jsonPath();
        json(customer.token()).body(Map.of(
                        "razorpayOrderId", init.getString("gatewayOrderId"),
                        "razorpayPaymentId", init.getString("mockPaymentId"),
                        "razorpaySignature", init.getString("mockSignature"),
                        "method", "CREDIT_CARD"))
                .post("/api/v1/payments/verify").then().statusCode(200);
        return placed;
    }

    @Test
    void verifiedReviewLifecycle() {
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        long productId = createProduct("Reviewable Gadget " + suffix, "600.00", "500.00", "5", 5);
        Auth buyer = registerCustomer();
        long addressId = createAddress(buyer.token());
        addToCart(buyer.token(), productId, 1);
        JsonPath placed = placeCodOrder(buyer.token(), addressId, "STANDARD", null);
        long orderId = placed.getLong("orderId");

        // cannot review before delivery
        Map<String, Object> reviewBody = new LinkedHashMap<>();
        reviewBody.put("rating", 5);
        reviewBody.put("title", "Excellent value");
        reviewBody.put("comment", "Really happy with this purchase. Works exactly as described.");
        reviewBody.put("imageUrls", List.of("/images/demo/sarees.svg"));
        json(buyer.token()).body(reviewBody)
                .post("/api/v1/products/" + productId + "/reviews").then().statusCode(403);

        deliverOrder(orderId);
        // unrelated user who never bought it cannot review
        Auth stranger = registerCustomer();
        json(stranger.token()).body(reviewBody)
                .post("/api/v1/products/" + productId + "/reviews").then().statusCode(403);

        Response createdResp = json(buyer.token()).body(reviewBody)
                .post("/api/v1/products/" + productId + "/reviews")
                .then().statusCode(201).extract().response();
        JsonPath review = createdResp.jsonPath();
        long reviewId = review.getLong("id");
        assertTrue(review.getBoolean("verifiedPurchase"));
        assertEquals("PUBLISHED", review.getString("status"));
        assertEquals(5, review.getInt("rating"));
        assertTrue(review.getBoolean("ownedByMe"));
        assertEquals(1, review.getList("imageUrls").size());

        // only one review per user/product
        json(buyer.token()).body(reviewBody).post("/api/v1/products/" + productId + "/reviews")
                .then().statusCode(409).body("code", equalTo("REVIEW_ALREADY_EXISTS"));
        // validation on rating
        Map<String, Object> bad = new LinkedHashMap<>(reviewBody);
        bad.put("rating", 6);
        json(buyer.token()).body(bad).post("/api/v1/products/" + productId + "/reviews").then().statusCode(400);

        // public listing and summary
        JsonPath page = given().accept("application/json").get("/api/v1/products/" + productId + "/reviews")
                .then().statusCode(200).extract().jsonPath();
        assertEquals(1, page.getInt("reviews.totalElements"));
        assertEquals(1, page.getList("reviews.content").size());
        assertEquals(1, page.getInt("summary.totalReviews"));
        JsonPath summary = given().accept("application/json").get("/api/v1/products/" + productId + "/reviews/summary")
                .then().statusCode(200).extract().jsonPath();
        assertEquals(1, summary.getInt("totalReviews"));
        assertEquals(5.0, summary.getDouble("averageRating"), 0.001);
        assertEquals(1, ((Number) summary.getMap("ratingDistribution").get("5")).intValue());

        // helpful toggle from another user
        JsonPath helpful = json(stranger.token()).post("/api/v1/reviews/" + reviewId + "/helpful")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(helpful.getBoolean("helpfulByMe"));
        assertEquals(1, helpful.getInt("helpfulCount"));
        JsonPath helpfulAgain = json(stranger.token()).post("/api/v1/reviews/" + reviewId + "/helpful")
                .then().statusCode(200).extract().jsonPath();
        assertFalse(helpfulAgain.getBoolean("helpfulByMe"));
        assertEquals(0, helpfulAgain.getInt("helpfulCount"));

        // owner edits; others cannot
        Map<String, Object> edit = new LinkedHashMap<>();
        edit.put("rating", 4);
        edit.put("title", "Good value");
        edit.put("comment", "Updated after a week of use - still very good.");
        json(stranger.token()).body(edit).put("/api/v1/reviews/" + reviewId).then().statusCode(403);
        JsonPath edited = json(buyer.token()).body(edit).put("/api/v1/reviews/" + reviewId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(4, edited.getInt("rating"));
        assertEquals("Good value", edited.getString("title"));
        assertEquals(4.0, given().accept("application/json").get("/api/v1/products/" + productId + "/reviews/summary")
                .then().statusCode(200).extract().jsonPath().getDouble("averageRating"), 0.001);

        // admin moderation: hiding removes it from the public list
        json(adminToken()).body(Map.of("status", "HIDDEN"))
                .put("/api/v1/admin/reviews/" + reviewId + "/status").then().statusCode(200)
                .body("status", equalTo("HIDDEN"));
        JsonPath hiddenPage = given().accept("application/json").get("/api/v1/products/" + productId + "/reviews")
                .then().statusCode(200).extract().jsonPath();
        assertEquals(0, hiddenPage.getList("reviews.content").size());
        JsonPath adminList = json(adminToken()).queryParam("status", "HIDDEN").get("/api/v1/admin/reviews")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(adminList.getList("content.id").stream().anyMatch(id -> ((Number) id).longValue() == reviewId));

        // owner deletes their review
        json(buyer.token()).delete("/api/v1/reviews/" + reviewId).then().statusCode(204);
        json(buyer.token()).delete("/api/v1/reviews/" + reviewId).then().statusCode(404);
    }

    @Test
    void returnAndRefundWorkflowForPaidOrder() {
        Auth customer = registerCustomer();
        long addressId = createAddress(customer.token());
        long lehengaId = productBySlug(LEHENGA_SLUG).getLong("id");
        int stockBefore = productBySlug(LEHENGA_SLUG).getInt("availableStock");
        JsonPath placed = placeAndPayOnline(customer, addressId, lehengaId, 1);
        long orderId = placed.getLong("orderId");

        // returns are only allowed for delivered orders
        json(customer.token()).body(Map.of("reason", "Damaged item", "description", "Arrived cracked"))
                .post("/api/v1/orders/" + orderId + "/return").then().statusCode(409)
                .body("code", equalTo("ORDER_NOT_DELIVERED"));

        deliverOrder(orderId);
        int stockAfterDelivery = productBySlug(LEHENGA_SLUG).getInt("availableStock");

        Response createdResp = json(customer.token())
                .body(Map.of("reason", "Damaged item", "description", "Arrived cracked"))
                .post("/api/v1/orders/" + orderId + "/return").then().statusCode(201).extract().response();
        JsonPath ret = createdResp.jsonPath();
        long returnId = ret.getLong("id");
        assertEquals("REQUESTED", ret.getString("status"));
        assertTrue(ret.getString("returnNumber").startsWith("RET-"));
        assertEqualsMoney("4128.82", ret.get("refundAmount"));

        // order moved to RETURN_REQUESTED and blocks a duplicate open return
        JsonPath orderAfterRequest = json(customer.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("RETURN_REQUESTED", orderAfterRequest.getString("status"));
        assertEquals((int) returnId, orderAfterRequest.getInt("activeReturnId"));
        assertEquals("REQUESTED", orderAfterRequest.getString("activeReturnStatus"));
        json(customer.token()).body(Map.of("reason", "Again", "description", "Duplicate"))
                .post("/api/v1/orders/" + orderId + "/return").then().statusCode(409)
                .body("code", equalTo("RETURN_ALREADY_EXISTS"));

        // customer lists and fetches the return; another user cannot
        JsonPath mine = json(customer.token()).get("/api/v1/returns").then().statusCode(200).extract().jsonPath();
        assertTrue(mine.getList("content.id").stream().anyMatch(id -> ((Number) id).longValue() == returnId));
        json(customer.token()).get("/api/v1/returns/" + returnId).then().statusCode(200)
                .body("status", equalTo("REQUESTED"));
        Auth other = registerCustomer();
        json(other.token()).get("/api/v1/returns/" + returnId).then().statusCode(404);

        // invalid jump REQUESTED -> COMPLETED is rejected
        json(adminToken()).body(Map.of("status", "COMPLETED", "adminNotes", "jump"))
                .put("/api/v1/admin/returns/" + returnId + "/status").then().statusCode(409);

        JsonPath approved = json(adminToken()).body(Map.of("status", "APPROVED", "adminNotes", "Approved after review"))
                .put("/api/v1/admin/returns/" + returnId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("APPROVED", approved.getString("status"));
        // refund amount cannot exceed the order total
        json(adminToken()).body(Map.of("status", "RECEIVED", "refundAmount", "999999.00"))
                .put("/api/v1/admin/returns/" + returnId + "/status").then().statusCode(400);

        JsonPath received = json(adminToken()).body(Map.of("status", "RECEIVED", "adminNotes", "Received at warehouse"))
                .put("/api/v1/admin/returns/" + returnId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("COMPLETED", received.getString("status"));
        assertNotNull(received.get("refund"));
        assertEquals("COMPLETED", received.getString("refund.status"));
        assertTrue(received.getString("refund.gatewayRefundId").startsWith("rfnd_mock_"));

        // stock restocked exactly once, order + payment marked refunded
        assertEquals(stockAfterDelivery + 1, productBySlug(LEHENGA_SLUG).getInt("availableStock"));
        JsonPath orderFinal = json(customer.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("REFUNDED", orderFinal.getString("status"));
        assertEquals("REFUNDED", orderFinal.getString("paymentStatus"));
        assertFalse(orderFinal.getBoolean("returnable"));
        assertFalse(orderFinal.getBoolean("cancellable"));

        // admin returns & refunds listings include the records
        JsonPath returnsList = json(adminToken()).queryParam("q", ret.getString("returnNumber"))
                .get("/api/v1/admin/returns").then().statusCode(200).extract().jsonPath();
        assertTrue(returnsList.getList("content.id").stream().anyMatch(id -> ((Number) id).longValue() == returnId));
        JsonPath refundsList = json(adminToken()).queryParam("status", "COMPLETED").get("/api/v1/admin/refunds")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(refundsList.getList("content.orderId").stream().anyMatch(id -> ((Number) id).longValue() == orderId));

        // no second return once refunded
        json(customer.token()).body(Map.of("reason", "Another", "description", "x"))
                .post("/api/v1/orders/" + orderId + "/return").then().statusCode(409);
    }

    @Test
    void returnRejectionWindowExpiryAndCancellation() {
        Auth customer = registerCustomer();
        long addressId = createAddress(customer.token());
        long chudidarId = productBySlug(CHUDIDAR_SLUG).getLong("id");

        // order 1: request then admin rejects; order goes back to DELIVERED and a new request is possible
        addToCart(customer.token(), chudidarId, 1);
        JsonPath first = placeCodOrder(customer.token(), addressId, "STANDARD", null);
        long firstId = first.getLong("orderId");
        deliverOrder(firstId);
        Response retResp = json(customer.token()).body(Map.of("reason", "Changed mind", "description", "No longer needed"))
                .post("/api/v1/orders/" + firstId + "/return").then().statusCode(201).extract().response();
        long returnId = retResp.jsonPath().getLong("id");
        // customer can cancel a requested return
        JsonPath cancelledReturn = json(customer.token()).post("/api/v1/returns/" + returnId + "/cancel")
                .then().statusCode(200).extract().jsonPath();
        assertEquals("CANCELLED", cancelledReturn.getString("status"));
        JsonPath orderRestored = json(customer.token()).get("/api/v1/orders/" + firstId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("DELIVERED", orderRestored.getString("status"));

        // request again, admin rejects
        Response secondRet = json(customer.token()).body(Map.of("reason", "Changed mind", "description", "Still not needed"))
                .post("/api/v1/orders/" + firstId + "/return").then().statusCode(201).extract().response();
        long secondReturnId = secondRet.jsonPath().getLong("id");
        JsonPath rejected = json(adminToken()).body(Map.of("status", "REJECTED", "adminNotes", "Outside policy exception"))
                .put("/api/v1/admin/returns/" + secondReturnId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("REJECTED", rejected.getString("status"));
        assertEquals("DELIVERED", json(customer.token()).get("/api/v1/orders/" + firstId)
                .then().statusCode(200).extract().jsonPath().getString("status"));
        // cannot move a rejected return again
        json(adminToken()).body(Map.of("status", "APPROVED"))
                .put("/api/v1/admin/returns/" + secondReturnId + "/status").then().statusCode(409);

        // order 2: delivered more than 7 days ago -> return window expired
        addToCart(customer.token(), chudidarId, 1);
        JsonPath second = placeCodOrder(customer.token(), addressId, "STANDARD", null);
        long secondId = second.getLong("orderId");
        deliverOrder(secondId);
        QuarkusTransaction.requiringNew().run(() -> {
            Order order = orderRepository.findById(secondId);
            order.deliveredAt = Instant.now().minusSeconds(8L * 24 * 3600);
        });
        json(customer.token()).body(Map.of("reason", "Too late", "description", "Late request"))
                .post("/api/v1/orders/" + secondId + "/return").then().statusCode(409)
                .body("code", equalTo("RETURN_WINDOW_EXPIRED"));
    }
}
