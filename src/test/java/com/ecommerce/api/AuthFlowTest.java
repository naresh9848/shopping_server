package com.ecommerce.api;

import com.ecommerce.support.ApiTestBase;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class AuthFlowTest extends ApiTestBase {

    @Inject
    MockMailbox mailbox;

    @BeforeEach
    void clearMail() {
        mailbox.clear();
    }

    @Test
    void registerLoginAndProfileWork() {
        Auth auth = registerCustomer();
        assertNotNull(auth.token());

        JsonPath me = json(auth.token()).get("/api/v1/users/me").then().statusCode(200).extract().jsonPath();
        assertEquals(auth.email(), me.getString("email"));
        assertEquals("CUSTOMER", me.getList("roles").get(0));
        assertFalse(me.getBoolean("emailVerified"));

        // unauthenticated access is rejected
        given().accept("application/json").get("/api/v1/users/me").then().statusCode(401);
        // protected endpoint does not accept a bogus token
        json("not-a-real-token").get("/api/v1/users/me").then().statusCode(401);
    }

    @Test
    void duplicateEmailAndPhoneAreRejected() {
        Auth auth = registerCustomer();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fullName", "Duplicate User");
        body.put("email", auth.email());
        body.put("phone", uniquePhone());
        body.put("password", "Test@12345");
        body.put("confirmPassword", "Test@12345");
        json().body(body).post("/api/v1/auth/register")
                .then().statusCode(409).body("code", org.hamcrest.Matchers.equalTo("EMAIL_IN_USE"));

        body.put("email", uniqueEmail("other"));
        body.put("password", "Test@12345");
        json().body(body).post("/api/v1/auth/register")
                .then().statusCode(201);
        // same phone again
        body.put("email", uniqueEmail("third"));
        json().body(body).post("/api/v1/auth/register")
                .then().statusCode(409).body("code", org.hamcrest.Matchers.equalTo("PHONE_IN_USE"));
    }

    @Test
    void emailVerificationLinkWorksOnce() {
        Auth auth = registerCustomer();
        String token = extractToken(auth.email(), "/verify-email?token=");
        assertNotNull(token);

        json().body(Map.of("token", token)).post("/api/v1/auth/verify-email").then().statusCode(200);
        JsonPath me = json(auth.token()).get("/api/v1/users/me").then().statusCode(200).extract().jsonPath();
        assertTrue(me.getBoolean("emailVerified"));
        // idempotent for an already verified user
        json().body(Map.of("token", token)).post("/api/v1/auth/verify-email").then().statusCode(200);
        // bogus token
        json().body(Map.of("token", "bogus-token")).post("/api/v1/auth/verify-email")
                .then().statusCode(400).body("code", org.hamcrest.Matchers.equalTo("INVALID_VERIFICATION_TOKEN"));
    }

    @Test
    void forgotAndResetPasswordFlow() {
        Auth auth = registerCustomer();
        mailbox.clear();
        // Generic response for unknown emails as well
        json().body(Map.of("email", "nobody@example.com")).post("/api/v1/auth/forgot-password").then().statusCode(200);
        assertTrue(mailbox.getMailsSentTo("nobody@example.com").isEmpty());

        json().body(Map.of("email", auth.email())).post("/api/v1/auth/forgot-password").then().statusCode(200);
        String resetToken = extractToken(auth.email(), "/reset-password?token=");
        assertNotNull(resetToken);

        // mismatched confirmation rejected
        json().body(Map.of("token", resetToken, "newPassword", "NewPass@12345", "confirmPassword", "Different@1"))
                .post("/api/v1/auth/reset-password").then().statusCode(400);

        json().body(Map.of("token", resetToken, "newPassword", "NewPass@12345", "confirmPassword", "NewPass@12345"))
                .post("/api/v1/auth/reset-password").then().statusCode(200);

        // token is single-use
        json().body(Map.of("token", resetToken, "newPassword", "Another@12345", "confirmPassword", "Another@12345"))
                .post("/api/v1/auth/reset-password").then().statusCode(400);

        // old password no longer works; new one does
        json().body(Map.of("email", auth.email(), "password", "Test@12345"))
                .post("/api/v1/auth/login").then().statusCode(401);
        Auth relogin = login(auth.email(), "NewPass@12345");
        assertNotNull(relogin.token());
        // previously issued access token has been invalidated
        json(auth.token()).get("/api/v1/users/me").then().statusCode(401)
                .body("code", org.hamcrest.Matchers.equalTo("TOKEN_REVOKED"));
    }

    @Test
    void refreshTokenRotationAndReuseDetection() {
        Auth auth = registerCustomer();
        Response refreshed = json().body(Map.of("refreshToken", auth.refreshToken()))
                .post("/api/v1/auth/refresh").then().statusCode(200).extract().response();
        String newAccess = refreshed.jsonPath().getString("accessToken");
        String newRefresh = refreshed.jsonPath().getString("refreshToken");
        assertNotEquals(auth.refreshToken(), newRefresh);
        assertNotEquals(auth.token(), newAccess);

        // Old token reuse is detected and revokes the whole token family
        json().body(Map.of("refreshToken", auth.refreshToken()))
                .post("/api/v1/auth/refresh").then().statusCode(401)
                .body("code", org.hamcrest.Matchers.equalTo("REFRESH_TOKEN_REUSED"));
        json().body(Map.of("refreshToken", newRefresh))
                .post("/api/v1/auth/refresh").then().statusCode(401);
        // the access token issued before reuse still works until it expires or tokenVersion changes
        json(newAccess).get("/api/v1/users/me").then().statusCode(200);
    }

    @Test
    void logoutAllInvalidatesAccessAndRefreshTokens() {
        Auth auth = registerCustomer();
        json(auth.token()).body(Map.of("logoutAll", true)).post("/api/v1/auth/logout").then().statusCode(200);
        json(auth.token()).get("/api/v1/users/me").then().statusCode(401)
                .body("code", org.hamcrest.Matchers.equalTo("TOKEN_REVOKED"));
        json().body(Map.of("refreshToken", auth.refreshToken()))
                .post("/api/v1/auth/refresh").then().statusCode(401);
    }

    @Test
    void accountLocksAfterFiveFailedLogins() {
        Auth auth = registerCustomer();
        for (int i = 0; i < 5; i++) {
            Response failure = json().body(Map.of("email", auth.email(), "password", "Wrong@12345"))
                    .post("/api/v1/auth/login");
            assertEquals(401, failure.statusCode());
            assertEquals("INVALID_CREDENTIALS", failure.jsonPath().getString("code"));
        }
        json().body(Map.of("email", auth.email(), "password", "Test@12345"))
                .post("/api/v1/auth/login").then().statusCode(423)
                .body("code", org.hamcrest.Matchers.equalTo("ACCOUNT_LOCKED"));
    }

    @Test
    void validationErrorsReturnFieldErrors() {
        Response response = json().body(Map.of(
                        "fullName", "X",
                        "email", "not-an-email",
                        "phone", "12345",
                        "password", "weak",
                        "confirmPassword", "weak"))
                .post("/api/v1/auth/register");
        assertEquals(400, response.statusCode());
        assertEquals("VALIDATION_ERROR", response.jsonPath().getString("code"));
        List<Map<String, Object>> fieldErrors = response.jsonPath().getList("fieldErrors");
        assertNotNull(fieldErrors);
        assertFalse(fieldErrors.isEmpty());
    }

    private String extractToken(String email, String linkFragment) {
        List<Mail> mails = mailbox.getMailsSentTo(email);
        assertFalse(mails.isEmpty(), "expected an email to " + email);
        String html = mails.get(mails.size() - 1).getHtml();
        assertNotNull(html);
        Matcher matcher = Pattern.compile(Pattern.quote(linkFragment) + "([A-Za-z0-9_\\-]+)").matcher(html);
        assertTrue(matcher.find(), "link not found in email: " + html);
        return matcher.group(1);
    }
}
