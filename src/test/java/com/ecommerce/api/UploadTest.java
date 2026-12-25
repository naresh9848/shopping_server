package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class UploadTest extends ApiTestBase {

    // 1x1 transparent PNG
    private static final byte[] PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x44, 0x41, 0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00,
            0x00, 0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
            (byte) 0xAE, 0x42, 0x60, (byte) 0x82};

    @Test
    void staffCanUploadAndAnyoneCanFetchTheStoredImage() {
        Response upload = given().accept("application/json")
                .header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + adminToken())
                .multiPart("file", "sample.png", PNG, "image/png")
                .post("/api/v1/uploads/images")
                .then().statusCode(200).extract().response();
        String url = upload.jsonPath().getString("url");
        String provider = upload.jsonPath().getString("provider");
        assertTrue(url.startsWith("/uploads/"));
        assertTrue(url.endsWith(".png"));
        assertTrue("local".equals(provider) || "cloudinary".equals(provider));

        if ("local".equals(provider)) {
            Response fetched = given().get(url).then().statusCode(200)
                    .contentType("image/png")
                    .header("X-Content-Type-Options", "nosniff").extract().response();
            assertArrayEquals(PNG, fetched.asByteArray());
        }

        // SVG is also accepted; manager may upload too
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"4\" height=\"4\"><rect width=\"4\" height=\"4\" fill=\"red\"/></svg>"
                .getBytes(StandardCharsets.UTF_8);
        Response svgUpload = given().accept("application/json")
                .header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + managerToken())
                .multiPart("file", "icon.svg", svg, "image/svg+xml")
                .post("/api/v1/uploads/images")
                .then().statusCode(200).extract().response();
        String svgUrl = svgUpload.jsonPath().getString("url");
        assertTrue(svgUrl.endsWith(".svg"));
        if ("local".equals(svgUpload.jsonPath().getString("provider"))) {
            byte[] fetched = given().get(svgUrl).then().statusCode(200).extract().asByteArray();
            assertArrayEquals(svg, fetched);
        }
    }

    @Test
    void uploadRejectsUnauthorizedUnsupportedAndOversizedFiles() {
        byte[] png = PNG;

        // anonymous and customers cannot upload
        given().header("X-Forwarded-For", uniqueIp())
                .multiPart("file", "sample.png", png, "image/png")
                .post("/api/v1/uploads/images").then().statusCode(401);
        Auth customer = registerCustomer();
        given().header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + customer.token())
                .multiPart("file", "sample.png", png, "image/png")
                .post("/api/v1/uploads/images").then().statusCode(403);

        // unsupported type
        byte[] text = "just some text".getBytes(StandardCharsets.UTF_8);
        given().header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + adminToken())
                .multiPart("file", "notes.txt", text, "text/plain")
                .post("/api/v1/uploads/images").then().statusCode(400)
                .body("code", equalTo("UNSUPPORTED_FILE_TYPE"));

        // disguised executable / script extension is rejected even when a binary content type is claimed
        given().header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + adminToken())
                .multiPart("file", "payload.exe", png, "image/png")
                .post("/api/v1/uploads/images").then().statusCode(400)
                .body("code", equalTo("UNSUPPORTED_FILE_TYPE"));

        // empty file
        given().header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + adminToken())
                .multiPart("file", "empty.png", new byte[0], "image/png")
                .post("/api/v1/uploads/images").then().statusCode(400);

        // oversize file (> 5 MB) is rejected
        byte[] big = new byte[5 * 1024 * 1024 + 10];
        Arrays.fill(big, (byte) 1);
        given().header("X-Forwarded-For", uniqueIp())
                .header("Authorization", "Bearer " + adminToken())
                .multiPart("file", "big.png", big, "image/png")
                .post("/api/v1/uploads/images").then().statusCode(400)
                .body("code", equalTo("FILE_TOO_LARGE"));

        // serving endpoint refuses missing and suspicious names
        given().get("/uploads/doesnotexist.png").then().statusCode(404);
        given().get("/uploads/evil.txt").then().statusCode(404);
    }
}
