package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class OrderLifecycleTest extends ApiTestBase {

    @Test
    void adminAndDeliveryPartnerFulfilCodOrder() {
        Auth customer = registerCustomer();
        long addressId = createAddress(customer.token());
        long kurtiId = productBySlug(KURTI_SLUG).getLong("id");
        addToCart(customer.token(), kurtiId, 1);
        JsonPath placed = placeCodOrder(customer.token(), addressId, "STANDARD", null);
        long orderId = placed.getLong("orderId");
        String orderNumber = placed.getString("orderNumber");

        Auth partner = login(DELIVERY_EMAIL, DELIVERY_PASSWORD);

        // admin sees the order in search and detail
        json(adminToken()).queryParam("q", orderNumber).get("/api/v1/admin/orders")
                .then().statusCode(200).body("content.orderNumber", hasItem(orderNumber));
        json(adminToken()).get("/api/v1/admin/orders/" + orderId).then().statusCode(200)
                .body("orderNumber", equalTo(orderNumber));

        // invalid transition from CONFIRMED straight to DELIVERED
        json(adminToken()).body(Map.of("status", "DELIVERED", "note", "skip"))
                .put("/api/v1/admin/orders/" + orderId + "/status").then().statusCode(409);
        // PENDING cannot be set manually
        json(adminToken()).body(Map.of("status", "PENDING"))
                .put("/api/v1/admin/orders/" + orderId + "/status").then().statusCode(400);

        JsonPath processing = json(adminToken()).body(Map.of("status", "PROCESSING", "note", "Packing"))
                .put("/api/v1/admin/orders/" + orderId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("PROCESSING", processing.getString("status"));

        JsonPath packed = json(adminToken()).body(Map.of("status", "PACKED", "note", "Ready to ship"))
                .put("/api/v1/admin/orders/" + orderId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("PACKED", packed.getString("status"));

        // shipping requires a valid delivery partner
        String tracking = "TRK" + System.nanoTime();
        json(adminToken()).body(Map.of("carrier", "BlueDart", "trackingNumber", tracking, "deliveryPartnerId", 999999))
                .post("/api/v1/admin/orders/" + orderId + "/ship").then().statusCode(400);
        // a customer id is not a delivery partner
        json(adminToken()).body(Map.of("carrier", "BlueDart", "trackingNumber", tracking, "deliveryPartnerId", customer.userId()))
                .post("/api/v1/admin/orders/" + orderId + "/ship").then().statusCode(400);

        JsonPath shipped = json(adminToken()).body(Map.of(
                        "carrier", "BlueDart", "trackingNumber", tracking, "deliveryPartnerId", partner.userId()))
                .post("/api/v1/admin/orders/" + orderId + "/ship").then().statusCode(200).extract().jsonPath();
        assertEquals("SHIPPED", shipped.getString("status"));
        assertEquals("ASSIGNED", shipped.getString("shipment.status"));
        assertEquals(tracking, shipped.getString("shipment.trackingNumber"));
        assertEquals("BlueDart", shipped.getString("shipment.carrier"));

        // admin shipment list + delivery partners lookup
        json(adminToken()).queryParam("status", "ASSIGNED").get("/api/v1/admin/shipments")
                .then().statusCode(200).body("content.orderId", hasItem((int) orderId));
        json(adminToken()).get("/api/v1/admin/delivery-partners")
                .then().statusCode(200).body("email", hasItem(DELIVERY_EMAIL));

        // admin cannot use the partner-only delivery API; customers can't either
        json(adminToken()).get("/api/v1/delivery/shipments").then().statusCode(403);
        json(customer.token()).get("/api/v1/delivery/shipments").then().statusCode(403);

        // delivery partner sees the assigned shipment
        JsonPath partnerShipments = json(partner.token()).get("/api/v1/delivery/shipments")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(partnerShipments.getList("content.orderId").stream()
                .anyMatch(id -> ((Number) id).longValue() == orderId));

        // partner may not cancel/assign shipments
        json(partner.token()).body(Map.of("status", "CANCELLED", "remarks", "nope"))
                .put("/api/v1/delivery/shipments/order/" + orderId + "/status").then().statusCode(403);

        JsonPath outForDelivery = json(partner.token()).body(Map.of(
                        "status", "OUT_FOR_DELIVERY", "location", "Bengaluru", "remarks", "Out for delivery"))
                .put("/api/v1/delivery/shipments/order/" + orderId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("OUT_FOR_DELIVERY", outForDelivery.getString("status"));
        JsonPath afterOfd = json(customer.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("OUT_FOR_DELIVERY", afterOfd.getString("status"));

        JsonPath delivered = json(partner.token()).body(Map.of(
                        "status", "DELIVERED", "location", "Bengaluru", "remarks", "Handed to customer"))
                .put("/api/v1/delivery/shipments/order/" + orderId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("DELIVERED", delivered.getString("status"));
        assertNotNull(delivered.get("deliveredAt"));

        // order now delivered, COD collected, returnable, tracking populated
        JsonPath detail = json(customer.token()).get("/api/v1/orders/" + orderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("DELIVERED", detail.getString("status"));
        assertEquals("PAID", detail.getString("paymentStatus"));
        assertNotNull(detail.getString("deliveredAt"));
        assertTrue(detail.getBoolean("returnable"));
        assertTrue(!detail.getBoolean("cancellable"));
        assertEquals("DELIVERED", detail.getString("shipment.status"));
        assertEquals("SUCCESS", detail.getString("payments[0].status"));

        JsonPath trackingView = json(customer.token()).get("/api/v1/orders/" + orderId + "/tracking")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(trackingView.getList("events").size() >= 4);
        assertEquals("DELIVERED", trackingView.getString("orderStatus"));
        assertEquals("DELIVERED", trackingView.getString("shipmentStatus"));

        // further transitions are rejected; cannot cancel after delivery
        json(partner.token()).body(Map.of("status", "OUT_FOR_DELIVERY"))
                .put("/api/v1/delivery/shipments/order/" + orderId + "/status").then().statusCode(409);
        json(customer.token()).body(Map.of("reason", "Too late"))
                .post("/api/v1/orders/" + orderId + "/cancel").then().statusCode(409);

        // notifications were generated for the customer
        json(customer.token()).get("/api/v1/notifications").then().statusCode(200)
                .body("totalElements", org.hamcrest.Matchers.greaterThan(0));
        JsonPath unread = json(customer.token()).get("/api/v1/notifications/unread-count")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(unread.getInt("unread") > 0);
        json(customer.token()).put("/api/v1/notifications/read-all").then().statusCode(200);
        assertEquals(0, json(customer.token()).get("/api/v1/notifications/unread-count")
                .then().statusCode(200).extract().jsonPath().getInt("unread"));
    }

    @Test
    void adminCancelsPaidOrderAndRefundCompletes() {
        Auth customer = registerCustomer();
        long addressId = createAddress(customer.token());
        long lehengaId = productBySlug(LEHENGA_SLUG).getLong("id");
        addToCart(customer.token(), lehengaId, 1);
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

        // admin cancels the paid, confirmed order -> automatic refund and stock restore
        JsonPath cancelled = json(adminToken()).body(Map.of("status", "CANCELLED", "note", "Out of stock at warehouse"))
                .put("/api/v1/admin/orders/" + orderId + "/status").then().statusCode(200).extract().jsonPath();
        assertEquals("CANCELLED", cancelled.getString("status"));
        assertEquals("REFUNDED", cancelled.getString("paymentStatus"));

        // refund listed for admins
        JsonPath refunds = json(adminToken()).queryParam("status", "COMPLETED").get("/api/v1/admin/refunds")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(refunds.getList("content.orderId").stream().anyMatch(id -> ((Number) id).longValue() == orderId));

        // customer cannot cancel/modify cancelled order; payment create rejected
        json(customer.token()).body(Map.of("reason", "again"))
                .post("/api/v1/orders/" + orderId + "/cancel").then().statusCode(409);
        json(customer.token()).body(Map.of("orderId", orderId))
                .post("/api/v1/payments/create").then().statusCode(409);
    }

    @Test
    void shippingRejectsDuplicateTrackingNumberWithConflict() {
        Auth customer = registerCustomer();
        long addressId = createAddress(customer.token());
        long kurtiId = productBySlug(KURTI_SLUG).getLong("id");
        String tracking = "TRKDUP" + System.nanoTime();

        // First order ships successfully with the tracking number
        addToCart(customer.token(), kurtiId, 1);
        long firstOrderId = placeCodOrder(customer.token(), addressId, "STANDARD", null).getLong("orderId");
        json(adminToken()).body(Map.of("status", "PROCESSING"))
                .put("/api/v1/admin/orders/" + firstOrderId + "/status").then().statusCode(200);
        json(adminToken()).body(Map.of("carrier", "BlueDart", "trackingNumber", tracking))
                .post("/api/v1/admin/orders/" + firstOrderId + "/ship").then().statusCode(200)
                .body("shipment.trackingNumber", equalTo(tracking));

        // Second order attempting to reuse the same tracking number -> clean 409, not 500
        addToCart(customer.token(), kurtiId, 1);
        long secondOrderId = placeCodOrder(customer.token(), addressId, "STANDARD", null).getLong("orderId");
        json(adminToken()).body(Map.of("status", "PROCESSING"))
                .put("/api/v1/admin/orders/" + secondOrderId + "/status").then().statusCode(200);
        json(adminToken()).body(Map.of("carrier", "Delhivery", "trackingNumber", tracking))
                .post("/api/v1/admin/orders/" + secondOrderId + "/ship").then().statusCode(409)
                .body("code", equalTo("TRACKING_NUMBER_IN_USE"));

        // The failed attempt changed nothing: second order is still PROCESSING, first keeps its tracking
        JsonPath secondOrder = json(adminToken()).get("/api/v1/admin/orders/" + secondOrderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals("PROCESSING", secondOrder.getString("status"));
        org.junit.jupiter.api.Assertions.assertNull(secondOrder.getString("shipment.trackingNumber"));
        JsonPath firstOrder = json(adminToken()).get("/api/v1/admin/orders/" + firstOrderId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(tracking, firstOrder.getString("shipment.trackingNumber"));
    }
}
