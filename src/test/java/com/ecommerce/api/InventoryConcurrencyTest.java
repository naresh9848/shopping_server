package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class InventoryConcurrencyTest extends ApiTestBase {

    @Test
    void concurrentCheckoutsNeverOversellStock() throws Exception {
        final int initialStock = 5;
        final int buyers = 8;
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        long productId = createProduct("Limited Edition " + suffix, "1000.00", "900.00", "5", initialStock);

        CountDownLatch ready = new CountDownLatch(buyers);
        CountDownLatch start = new CountDownLatch(1);
        ConcurrentLinkedQueue<String> outcomes = new ConcurrentLinkedQueue<>();
        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        try {
            for (int i = 0; i < buyers; i++) {
                pool.submit(() -> {
                    try {
                        Auth buyer = registerCustomer();
                        long addressId = createAddress(buyer.token());
                        addToCart(buyer.token(), productId, 1);
                        ready.countDown();
                        start.await(60, TimeUnit.SECONDS);
                        Response response = json(buyer.token()).body(Map.of(
                                        "addressId", addressId, "shippingMethodCode", "STANDARD", "paymentMethod", "COD"))
                                .post("/api/v1/checkout/place-order");
                        String code = response.statusCode() == 201 ? "OK" : response.jsonPath().getString("code");
                        outcomes.add(response.statusCode() + ":" + code);
                    } catch (Throwable t) {
                        outcomes.add("ERROR:" + t.getClass().getSimpleName() + ":" + t.getMessage());
                    }
                });
            }
            assertTrue(ready.await(90, TimeUnit.SECONDS), "all buyers should be ready to check out");
            start.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(90, TimeUnit.SECONDS), "checkout requests should complete");
        } finally {
            pool.shutdownNow();
        }

        List<String> results = new ArrayList<>(outcomes);
        long success = results.stream().filter(r -> r.startsWith("201:OK")).count();
        long soldOut = results.stream().filter(r -> r.startsWith("409:")).count();
        System.out.println("Concurrent checkout outcomes: " + results);
        assertEquals(buyers, results.size(), "all buyers must get a response: " + results);
        assertEquals(initialStock, success, "exactly the available stock should be sold: " + results);
        assertEquals(buyers - initialStock, soldOut, "remaining buyers should receive 409: " + results);
        for (String result : results) {
            if (result.startsWith("409:")) {
                assertTrue(result.equals("409:INSUFFICIENT_STOCK") || result.equals("409:OUT_OF_STOCK"),
                        "unexpected failure: " + result);
            }
        }

        // final inventory state is consistent: nothing available, nothing reserved, everything sold
        JsonPath product = json(adminToken()).get("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath();
        assertEquals(0, product.getInt("availableStock"));
        assertEquals(0, product.getInt("reservedStock"));
        assertEquals(initialStock, product.getInt("soldStock"));
        assertEquals("OUT_OF_STOCK", product.getString("stockStatus"));

        // the stock ledger has exactly `initialStock` SALE transactions for this product
        JsonPath txns = json(adminToken()).queryParam("size", 50)
                .get("/api/v1/admin/inventory/" + productId + "/transactions")
                .then().statusCode(200).extract().jsonPath();
        long saleCount = txns.getList("content").stream()
                .filter(t -> "SALE".equals(((Map<?, ?>) t).get("type"))).count();
        assertEquals(initialStock, saleCount);

        // a later buyer cannot add the sold-out product to their cart
        Auth late = registerCustomer();
        long lateAddress = createAddress(late.token());
        Response addAttempt = json(late.token()).body(Map.of("productId", productId, "quantity", 1))
                .post("/api/v1/cart/items");
        assertEquals(409, addAttempt.statusCode(), "adding an out-of-stock product should be rejected: " + addAttempt.asString());
        // even with an empty cart, placing an order is rejected
        json(late.token()).body(Map.of("addressId", lateAddress, "shippingMethodCode", "STANDARD", "paymentMethod", "COD"))
                .post("/api/v1/checkout/place-order").then().statusCode(400);
    }
}
