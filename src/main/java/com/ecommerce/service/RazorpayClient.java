package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.entity.Payment;
import com.ecommerce.exception.ApiException;
import com.ecommerce.util.Hashing;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thin Razorpay REST client. When {@code app.razorpay.mock-enabled=true} (development/test default)
 * no network calls are made: orders, payment signatures and refunds are simulated with HMACs using
 * the configured mock secret, while the real HMAC verification path stays identical.
 */
@ApplicationScoped
public class RazorpayClient {

    private static final Logger LOG = Logger.getLogger(RazorpayClient.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    @Inject
    AppProperties properties;

    @Inject
    ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public record GatewayOrder(String id, String raw) {
    }

    public record GatewayPayment(String id, String orderId, String status, long amountPaise, String method) {
    }

    public record GatewayRefund(String id, String status, long amountPaise) {
    }

    public boolean isMock() {
        return properties.razorpay().mockEnabled();
    }

    /** Public key id handed to the browser checkout (test/mock placeholder when running in mock mode). */
    public String publicKeyId() {
        String keyId = properties.razorpay().keyId().orElse(null);
        if (isMock()) {
            return keyId == null || keyId.isBlank() ? "rzp_test_mock_key" : keyId;
        }
        requireConfigured();
        return keyId;
    }

    public String currency() {
        String currency = properties.razorpay().currency();
        return currency == null || currency.isBlank() ? "INR" : currency.toUpperCase();
    }

    public static long toPaise(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public String createOrder(Payment payment, String receipt) {
        if (isMock()) {
            return "order_mock_" + randomToken(14);
        }
        requireConfigured();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", toPaise(payment.amount));
        body.put("currency", payment.currency);
        body.put("receipt", receipt.length() > 40 ? receipt.substring(0, 40) : receipt);
        body.put("notes", Map.of("orderNumber", receipt));
        JsonNode response = post("/orders", body);
        String id = response.path("id").asText(null);
        if (id == null || id.isBlank()) {
            throw ApiException.serviceUnavailable("PAYMENT_GATEWAY_ERROR", "Payment gateway did not return an order id");
        }
        return id;
    }

    public String newMockPaymentId() {
        return "pay_mock_" + randomToken(12);
    }

    /** Signature for the simulated checkout: HMAC_SHA256(orderId + "|" + paymentId, mockSecret). */
    public String mockSignature(String gatewayOrderId, String mockPaymentId) {
        return Hashing.hmacSha256Hex(gatewayOrderId + "|" + mockPaymentId, mockSecret());
    }

    public boolean verifyPaymentSignature(String gatewayOrderId, String paymentId, String signature) {
        if (gatewayOrderId == null || paymentId == null || signature == null) {
            return false;
        }
        String secret = isMock() ? mockSecret() : properties.razorpay().keySecret().orElse(null);
        if (secret == null || secret.isBlank()) {
            return false;
        }
        String expected = Hashing.hmacSha256Hex(gatewayOrderId + "|" + paymentId, secret);
        return Hashing.constantTimeEquals(expected, signature);
    }

    public GatewayPayment fetchPayment(String paymentId) {
        if (isMock()) {
            return new GatewayPayment(paymentId, null, "captured", -1, null);
        }
        requireConfigured();
        JsonNode node = get("/payments/" + paymentId);
        return new GatewayPayment(
                node.path("id").asText(null),
                node.path("order_id").asText(null),
                node.path("status").asText(null),
                node.path("amount").asLong(-1),
                node.path("method").asText(null));
    }

    public void verifyWebhookSignature(String rawBody, String signature) {
        String secret = properties.razorpay().webhookSecret().orElse(null);
        if (secret == null || secret.isBlank()) {
            throw ApiException.serviceUnavailable("WEBHOOK_NOT_CONFIGURED", "Webhook secret is not configured");
        }
        if (signature == null || signature.isBlank()) {
            throw ApiException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "Missing webhook signature");
        }
        String expected = Hashing.hmacSha256Hex(rawBody, secret);
        if (!Hashing.constantTimeEquals(expected, signature)) {
            throw ApiException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "Webhook signature verification failed");
        }
    }

    public GatewayRefund createRefund(String gatewayPaymentId, BigDecimal amount, String notes) {
        if (isMock()) {
            return new GatewayRefund("rfnd_mock_" + randomToken(14), "processed", toPaise(amount));
        }
        requireConfigured();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", toPaise(amount));
        if (notes != null && !notes.isBlank()) {
            body.put("notes", Map.of("reason", notes.length() > 200 ? notes.substring(0, 200) : notes));
        }
        JsonNode response = post("/payments/" + gatewayPaymentId + "/refund", body);
        String id = response.path("id").asText(null);
        if (id == null || id.isBlank()) {
            throw ApiException.serviceUnavailable("REFUND_GATEWAY_ERROR", "Payment gateway did not return a refund id");
        }
        return new GatewayRefund(id, response.path("status").asText("pending"), response.path("amount").asLong(0));
    }

    private void requireConfigured() {
        String keyId = properties.razorpay().keyId().orElse(null);
        String keySecret = properties.razorpay().keySecret().orElse(null);
        if (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank()) {
            throw ApiException.serviceUnavailable("PAYMENT_GATEWAY_NOT_CONFIGURED",
                    "Online payments are not configured. Please choose cash on delivery or try again later.");
        }
    }

    private String mockSecret() {
        String secret = properties.razorpay().mockSecret();
        return secret == null || secret.isBlank() ? "dev_razorpay_mock_secret" : secret;
    }

    private JsonNode post(String path, Object body) {
        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = authenticatedRequest(path).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json)).build();
            return send(request);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            LOG.errorf("Razorpay POST %s failed: %s", path, e.getMessage());
            throw ApiException.serviceUnavailable("PAYMENT_GATEWAY_ERROR", "Unable to reach the payment gateway. Please try again.");
        }
    }

    private JsonNode get(String path) {
        try {
            HttpRequest request = authenticatedRequest(path).GET().build();
            return send(request);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            LOG.errorf("Razorpay GET %s failed: %s", path, e.getMessage());
            throw ApiException.serviceUnavailable("PAYMENT_GATEWAY_ERROR", "Unable to reach the payment gateway. Please try again.");
        }
    }

    private JsonNode send(HttpRequest request) throws Exception {
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String body = response.body() == null ? "" : response.body();
            LOG.warnf("Razorpay returned HTTP %d: %s", response.statusCode(), body.length() > 500 ? body.substring(0, 500) : body);
            throw ApiException.serviceUnavailable("PAYMENT_GATEWAY_ERROR", "The payment gateway rejected the request. Please try again.");
        }
        return objectMapper.readTree(response.body());
    }

    private HttpRequest.Builder authenticatedRequest(String path) {
        String baseUrl = properties.razorpay().apiBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://api.razorpay.com/v1";
        }
        String credentials = properties.razorpay().keyId().orElse("") + ":" + properties.razorpay().keySecret().orElse("");
        String basic = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Basic " + basic)
                .header("Accept", "application/json");
    }

    private static String randomToken(int bytes) {
        return Hashing.secureToken(bytes).replace("-", "A").replace("_", "B").toLowerCase();
    }
}
