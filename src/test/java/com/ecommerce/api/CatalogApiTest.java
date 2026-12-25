package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class CatalogApiTest extends ApiTestBase {

    @Test
    void storefrontCatalogIsPublicAndFilterable() {
        given().accept("application/json").get("/api/v1/categories")
                .then().statusCode(200).body("size()", greaterThanOrEqualTo(6))
                .body("slug", hasItem("lehengas"));

        JsonPath lehengas = given().accept("application/json")
                .queryParam("category", "lehengas").queryParam("size", 50)
                .get("/api/v1/products").then().statusCode(200).extract().jsonPath();
        List<Map<String, Object>> items = lehengas.getList("content");
        assertFalse(items.isEmpty());
        for (Map<String, Object> item : items) {
            assertEquals("lehengas", item.get("categorySlug"));
        }

        JsonPath search = given().accept("application/json")
                .queryParam("q", "lehenga").get("/api/v1/products")
                .then().statusCode(200).extract().jsonPath();
        assertTrue(search.getList("content").stream()
                .anyMatch(p -> String.valueOf(((Map<?, ?>) p).get("slug")).equals(LEHENGA_SLUG)));

        JsonPath sorted = given().accept("application/json")
                .queryParam("category", "lehengas").queryParam("sort", "price_asc").queryParam("size", 20)
                .get("/api/v1/products").then().statusCode(200).extract().jsonPath();
        List<Object> prices = sorted.getList("content.sellingPrice");
        for (int i = 1; i < prices.size(); i++) {
            assertTrue(new java.math.BigDecimal(prices.get(i - 1).toString())
                            .compareTo(new java.math.BigDecimal(prices.get(i).toString())) <= 0,
                    "expected ascending selling prices");
        }

        JsonPath paged = given().accept("application/json")
                .queryParam("page", 0).queryParam("size", 5)
                .get("/api/v1/products").then().statusCode(200).extract().jsonPath();
        assertEquals(5, paged.getList("content").size());
        assertTrue(((Number) paged.get("totalElements")).longValue() >= 18);
        assertTrue(paged.getBoolean("first"));
        assertFalse(paged.getBoolean("last"));

        given().accept("application/json").queryParam("featuredOnly", true).queryParam("size", 50)
                .get("/api/v1/products").then().statusCode(200)
                .body("content.featured", org.hamcrest.Matchers.everyItem(equalTo(true)));
        given().accept("application/json").queryParam("discountedOnly", true).queryParam("size", 50)
                .get("/api/v1/products").then().statusCode(200)
                .body("content.discountPercent", org.hamcrest.Matchers.everyItem(greaterThan(0)));

        // invalid sort falls back gracefully instead of failing
        given().accept("application/json").queryParam("sort", "not-a-sort")
                .get("/api/v1/products").then().statusCode(200);
    }

    @Test
    void productDetailHomeSectionsAndFacets() {
        JsonPath kurti = productBySlug(KURTI_SLUG);
        assertEquals("Printed Cotton Kurti", kurti.getString("name"));
        assertEqualsMoney("799.00", kurti.get("price"));
        assertEqualsMoney("549.00", kurti.get("sellingPrice"));
        assertEqualsMoney("5", kurti.get("taxPercentage"));
        assertTrue(kurti.getInt("availableStock") > 0);
        assertFalse(kurti.getList("sizes").isEmpty());
        assertFalse(kurti.getList("colors").isEmpty());
        assertFalse(kurti.getList("attributes").isEmpty());
        assertFalse(kurti.getList("images").isEmpty());
        assertNotNull(kurti.getString("categorySlug"));
        // Seeded colours carry hex codes and each colour owns its own gallery images.
        assertNotNull(kurti.getString("colors[0].hexCode"));
        List<Map<String, Object>> kurtiImages = kurti.getList("images");
        String firstColor = kurti.getString("colors[0].value");
        long firstColorImages = kurtiImages.stream().filter(i -> firstColor.equals(i.get("color"))).count();
        assertTrue(firstColorImages >= 2, "expected at least two images for " + firstColor);
        assertTrue(kurtiImages.stream().anyMatch(i -> i.get("url").toString().contains("printed-cotton-kurti-mustard")));

        given().accept("application/json").get("/api/v1/products/id/" + kurti.getLong("id") + "/related?limit=4")
                .then().statusCode(200).body("size()", greaterThan(0))
                .body("id", org.hamcrest.Matchers.not(hasItem(kurti.getInt("id"))));

        given().accept("application/json").get("/api/v1/products/featured?limit=4")
                .then().statusCode(200).body("size()", equalTo(4));
        given().accept("application/json").get("/api/v1/products/new-arrivals?limit=3")
                .then().statusCode(200).body("size()", equalTo(3));
        given().accept("application/json").get("/api/v1/products/best-sellers?limit=3")
                .then().statusCode(200).body("size()", equalTo(3));
        given().accept("application/json").get("/api/v1/products/discounted?limit=3")
                .then().statusCode(200).body("size()", equalTo(3));

        JsonPath facets = given().accept("application/json").queryParam("category", "lehengas")
                .get("/api/v1/products/facets").then().statusCode(200).extract().jsonPath();
        assertTrue(((Number) facets.get("totalProducts")).longValue() >= 3);
        assertNotNull(facets.get("minPrice"));
        assertNotNull(facets.get("maxPrice"));
        assertFalse(facets.getList("brands").isEmpty());

        given().accept("application/json").get("/api/v1/products/does-not-exist")
                .then().statusCode(404).body("code", equalTo("PRODUCT_NOT_FOUND"));
        given().accept("application/json").get("/api/v1/brands")
                .then().statusCode(200).body("size()", greaterThanOrEqualTo(7));
        given().accept("application/json").get("/api/v1/banners")
                .then().statusCode(200).body("size()", greaterThanOrEqualTo(3));
        given().accept("application/json").get("/api/v1/settings/store")
                .then().statusCode(200).body("storeName", equalTo("VV Boutique"));
        given().accept("application/json").get("/api/v1/shipping-methods?taxableAmount=600")
                .then().statusCode(200).body("size()", greaterThanOrEqualTo(2));
    }

    @Test
    void customerCannotUseAdminCatalogEndpoints() {
        Auth customer = registerCustomer();
        Map<String, Object> category = new LinkedHashMap<>();
        category.put("name", "Forbidden Category");
        json(customer.token()).body(category).post("/api/v1/admin/categories").then().statusCode(403);
        json(customer.token()).get("/api/v1/admin/products").then().statusCode(403);
        given().accept("application/json").get("/api/v1/admin/products").then().statusCode(401);
        // Catalog writes require one of the admin roles, never plain customers.
        json(customer.token()).body(Map.of("quantityDelta", 5, "reason", "nope")).put("/api/v1/admin/inventory/1/adjust").then().statusCode(403);
    }

    @Test
    void adminCanManageCategoryBrandAndProductLifecycle() {
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        String categoryName = "Test Drapes " + suffix;
        String categorySlug = "test-gadgets-" + suffix;
        Response catResp = json(managerToken()).body(Map.of(
                        "name", categoryName, "slug", categorySlug, "description", "Test category", "enabled", true, "sortOrder", 99))
                .post("/api/v1/admin/categories").then().statusCode(201).extract().response();
        long categoryId = catResp.jsonPath().getLong("id");
        assertEquals(categorySlug, catResp.jsonPath().getString("slug"));

        // duplicate slug is made unique instead of clashing
        Response dupResp = json(adminToken()).body(Map.of("name", "Duplicate " + suffix, "slug", categorySlug))
                .post("/api/v1/admin/categories").then().statusCode(201).extract().response();
        assertNotEquals(categorySlug, dupResp.jsonPath().getString("slug"));
        assertTrue(dupResp.jsonPath().getString("slug").startsWith(categorySlug + "-"));
        json(adminToken()).delete("/api/v1/admin/categories/" + dupResp.jsonPath().getLong("id")).then().statusCode(204);

        String brandName = "Test Brand " + suffix;
        Response brandResp = json(adminToken()).body(Map.of("name", brandName, "logoUrl", "/images/demo/brand-kashi-silk.svg"))
                .post("/api/v1/admin/brands").then().statusCode(201).extract().response();
        long brandId = brandResp.jsonPath().getLong("id");
        String brandSlug = brandResp.jsonPath().getString("slug");
        assertNotNull(brandSlug);

        String productName = "Test Widget " + suffix;
        Map<String, Object> product = new LinkedHashMap<>();
        product.put("name", productName);
        product.put("sku", "TST-LIFE-" + suffix);
        product.put("shortDescription", "A test widget");
        product.put("description", "Long description for the test widget.");
        product.put("categoryId", categoryId);
        product.put("brandId", brandId);
        product.put("price", "1000.00");
        product.put("discountPrice", "800.00");
        product.put("taxPercentage", "10");
        product.put("status", "DRAFT");
        product.put("featured", true);
        product.put("lowStockThreshold", 3);
        product.put("initialStock", 12);
        product.put("images", List.of(
                Map.of("url", "/images/demo/products/printed-cotton-kurti-mustard-1.svg", "altText", "Front", "color", "Black", "primary", true),
                Map.of("url", "/images/demo/products/printed-cotton-kurti-mustard-2.svg", "altText", "Detail", "color", "Black")));
        product.put("variants", List.of(
                Map.of("type", "SIZE", "value", "M"),
                Map.of("type", "COLOR", "value", "Black", "hexCode", "#111111")));
        product.put("attributes", List.of(Map.of("name", "Warranty", "value", "1 year")));
        Response createdResp = json(managerToken()).body(product)
                .post("/api/v1/admin/products").then().statusCode(201).extract().response();
        JsonPath created = createdResp.jsonPath();
        long productId = created.getLong("id");
        String slug = created.getString("slug");
        assertEquals("DRAFT", created.getString("status"));
        assertEquals(12, created.getInt("availableStock"));
        assertEquals(1, created.getList("sizes").size());
        assertEquals("Black", created.getString("colors[0].value"));
        assertEquals(2, created.getList("images").size());
        assertEquals("Black", created.getString("images[0].color"));
        assertEquals("Black", created.getString("images[1].color"));
        assertEquals(Boolean.TRUE, created.getBoolean("images[0].primary"));

        // draft product is hidden from the storefront
        given().accept("application/json").get("/api/v1/products/" + slug).then().statusCode(404);
        // ... but previewable by staff
        given().accept("application/json").queryParam("preview", true)
                .header("Authorization", "Bearer " + adminToken())
                .get("/api/v1/products/" + slug).then().statusCode(200).body("id", equalTo((int) productId));

        // invalid discount price rejected
        Map<String, Object> invalid = new LinkedHashMap<>(product);
        invalid.put("name", "Invalid Widget " + suffix);
        invalid.put("discountPrice", "2000.00");
        json(adminToken()).body(invalid).post("/api/v1/admin/products").then().statusCode(400);

        // activate and update
        product.put("status", "ACTIVE");
        product.put("discountPrice", "750.00");
        JsonPath updated = json(adminToken()).body(product).put("/api/v1/admin/products/" + productId)
                .then().statusCode(200).extract().jsonPath();
        assertEqualsMoney("750.00", updated.get("sellingPrice"));
        JsonPath storefront = given().accept("application/json").get("/api/v1/products/" + slug)
                .then().statusCode(200).extract().jsonPath();
        assertEquals((int) productId, storefront.getInt("id"));
        assertEquals(brandName, storefront.getString("brandName"));
        assertEquals(1, storefront.getList("sizes").size());

        // add (colour-tagged) and remove an image
        JsonPath withImage = json(adminToken()).body(Map.of("url", "/images/demo/products/printed-cotton-kurti-teal-1.svg",
                        "altText", "Extra image", "color", "White"))
                .post("/api/v1/admin/products/" + productId + "/images").then().statusCode(200).extract().jsonPath();
        long imageId = withImage.getLong("images[0].id");
        assertEquals(3, withImage.getList("images").size());
        assertEquals("White", withImage.getString("images[2].color"));
        json(adminToken()).delete("/api/v1/admin/products/" + productId + "/images/" + imageId).then().statusCode(200);

        // soft delete hides the product everywhere
        json(adminToken()).delete("/api/v1/admin/products/" + productId).then().statusCode(204);
        given().accept("application/json").get("/api/v1/products/" + slug).then().statusCode(404);
        json(adminToken()).get("/api/v1/admin/products/" + productId).then().statusCode(404);
        // deleting a category that still has products is rejected or soft-deletes only empty ones
        json(adminToken()).delete("/api/v1/admin/categories/" + categoryId).then().statusCode(204);
        json(adminToken()).delete("/api/v1/admin/brands/" + brandId).then().statusCode(204);
    }
}
