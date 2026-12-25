package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.payment.PaymentDtos.PaymentFailureRequest;
import com.ecommerce.dto.payment.PaymentDtos.PaymentInitResponse;
import com.ecommerce.dto.payment.PaymentDtos.PaymentResultResponse;
import com.ecommerce.dto.payment.PaymentDtos.VerifyPaymentRequest;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.InventoryTransaction;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentTransaction;
import com.ecommerce.entity.Shipment;
import com.ecommerce.enums.GatewayType;
import com.ecommerce.enums.InventoryTransactionType;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentMethod;
import com.ecommerce.enums.PaymentStatus;
import com.ecommerce.enums.PaymentTransactionType;
import com.ecommerce.enums.TransactionStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.InventoryTransactionRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentTransactionRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.service.RazorpayClient.GatewayPayment;
import com.ecommerce.util.Hashing;
import com.ecommerce.util.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Online payment lifecycle: initiate a Razorpay order, verify the checkout signature,
 * record failures and process signed webhooks idempotently.
 */
@ApplicationScoped
public class PaymentService {

    private static final Logger LOG = Logger.getLogger(PaymentService.class);

    @Inject
    AppProperties properties;

    @Inject
    OrderRepository orderRepository;

    @Inject
    PaymentRepository paymentRepository;

    @Inject
    PaymentTransactionRepository paymentTransactionRepository;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    InventoryTransactionRepository inventoryTransactionRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    ShipmentService shipmentService;

    @Inject
    RefundService refundService;

    @Inject
    RazorpayClient razorpayClient;

    @Inject
    NotificationService notificationService;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    @Inject
    ObjectMapper objectMapper;

    @Transactional
    public PaymentInitResponse initiate(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUser(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Order not found"));
        if (order.paymentMethod == PaymentMethod.COD) {
            throw ApiException.badRequest("COD_ORDER", "This order is cash on delivery; online payment is not required");
        }
        if (order.paymentStatus == PaymentStatus.PAID || order.paymentStatus == PaymentStatus.PARTIALLY_REFUNDED
                || order.paymentStatus == PaymentStatus.REFUNDED) {
            throw ApiException.conflict("ALREADY_PAID", "This order has already been paid");
        }
        Instant now = Instant.now();
        if (order.status != OrderStatus.PENDING) {
            throw ApiException.conflict("ORDER_NOT_PAYABLE", "This order can no longer be paid online");
        }
        if (order.paymentExpiresAt != null && !order.paymentExpiresAt.isAfter(now)) {
            throw ApiException.conflict("PAYMENT_WINDOW_EXPIRED",
                    "The payment window for this order has expired. Please place a new order.");
        }

        Payment payment = paymentRepository.findLatestByOrderIdForUpdate(order.id)
                .filter(p -> p.gateway == GatewayType.RAZORPAY
                        && (p.status == TransactionStatus.CREATED || p.status == TransactionStatus.PENDING
                        || p.status == TransactionStatus.FAILED))
                .orElse(null);
        if (payment == null || payment.status == TransactionStatus.FAILED) {
            long count = paymentRepository.count("order.id", order.id);
            payment = new Payment();
            payment.order = order;
            payment.user = order.user;
            payment.gateway = GatewayType.RAZORPAY;
            payment.amount = Money.scale(order.grandTotal);
            payment.currency = order.currency;
            payment.status = TransactionStatus.CREATED;
            payment.method = order.paymentMethod;
            payment.idempotencyKey = "ORDER-" + order.id + "-PAY-" + (count + 1) + "-" + Hashing.secureToken(4);
            paymentRepository.persist(payment);
            paymentRepository.flush();
        }

        if (payment.gatewayOrderId == null) {
            String gatewayOrderId = razorpayClient.createOrder(payment, order.orderNumber);
            payment.gatewayOrderId = gatewayOrderId;
            payment.status = TransactionStatus.PENDING;
            addTxn(payment, PaymentTransactionType.ORDER_CREATED, gatewayOrderId, payment.amount, "CREATED", null, null);
            paymentRepository.flush();
        } else if (payment.status == TransactionStatus.CREATED) {
            payment.status = TransactionStatus.PENDING;
        }

        String mockPaymentId = null;
        String mockSignature = null;
        if (razorpayClient.isMock()) {
            mockPaymentId = razorpayClient.newMockPaymentId();
            mockSignature = razorpayClient.mockSignature(payment.gatewayOrderId, mockPaymentId);
        }
        return new PaymentInitResponse(
                payment.id,
                order.id,
                order.orderNumber,
                payment.gatewayOrderId,
                Money.scale(payment.amount),
                payment.currency,
                razorpayClient.publicKeyId(),
                razorpayClient.isMock(),
                mockPaymentId,
                mockSignature,
                payment.status.name(),
                "VV Boutique order " + order.orderNumber,
                order.user.fullName,
                order.user.email,
                order.user.phone);
    }

    @Transactional
    public PaymentResultResponse verify(Long userId, VerifyPaymentRequest request) {
        Payment payment = paymentRepository.findByGatewayOrderIdForUpdate(request.razorpayOrderId())
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Payment not found for this order"));
        if (!payment.user.id.equals(userId)) {
            throw ApiException.forbidden("You do not have access to this payment");
        }
        Order order = payment.order;
        if (payment.status == TransactionStatus.SUCCESS && order.paymentStatus == PaymentStatus.PAID) {
            return toResult(payment, "Payment already verified");
        }
        if (order.status != OrderStatus.PENDING) {
            throw ApiException.conflict("ORDER_NOT_PAYABLE", "This order can no longer be paid");
        }
        if (order.paymentExpiresAt != null && !order.paymentExpiresAt.isAfter(Instant.now())) {
            throw ApiException.conflict("PAYMENT_WINDOW_EXPIRED",
                    "The payment window for this order has expired. If money was deducted it will be refunded automatically.");
        }
        if (!razorpayClient.verifyPaymentSignature(request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature())) {
            auditService.log(userId, "PAYMENT_SIGNATURE_INVALID", "Payment", String.valueOf(payment.id),
                    "Signature verification failed for gateway order " + request.razorpayOrderId());
            throw ApiException.badRequest("INVALID_PAYMENT_SIGNATURE",
                    "We could not verify this payment. If money was deducted, it will be refunded automatically.");
        }
        PaymentMethod method = request.method();
        GatewayPayment gatewayPayment = null;
        if (!razorpayClient.isMock()) {
            gatewayPayment = razorpayClient.fetchPayment(request.razorpayPaymentId());
            if (!"captured".equalsIgnoreCase(gatewayPayment.status())) {
                if ("failed".equalsIgnoreCase(gatewayPayment.status())) {
                    markFailed(payment, request.razorpayPaymentId(), "Payment failed at gateway");
                    return toResult(payment, "Payment failed");
                }
                throw ApiException.badRequest("PAYMENT_NOT_CAPTURED", "Payment has not been captured yet. Please try again in a moment.");
            }
            if (!request.razorpayOrderId().equals(gatewayPayment.orderId())) {
                throw ApiException.badRequest("PAYMENT_MISMATCH", "Payment does not belong to this order");
            }
            if (gatewayPayment.amountPaise() != RazorpayClient.toPaise(payment.amount)) {
                auditService.log(userId, "PAYMENT_AMOUNT_MISMATCH", "Payment", String.valueOf(payment.id),
                        "Gateway amount " + gatewayPayment.amountPaise() + " does not match expected " + RazorpayClient.toPaise(payment.amount));
                throw ApiException.badRequest("PAYMENT_AMOUNT_MISMATCH", "Paid amount does not match the order total");
            }
            if (method == null) {
                method = mapGatewayMethod(gatewayPayment.method());
            }
        }
        markSuccess(payment, request.razorpayPaymentId(), method, "Payment verified via checkout signature", null, null);
        return toResult(payment, "Payment successful");
    }

    @Transactional
    public PaymentResultResponse failed(Long userId, PaymentFailureRequest request) {
        Payment payment = paymentRepository.findByGatewayOrderIdForUpdate(request.razorpayOrderId())
                .orElseThrow(() -> ApiException.notFound("PAYMENT_NOT_FOUND", "Payment not found for this order"));
        if (!payment.user.id.equals(userId)) {
            throw ApiException.forbidden("You do not have access to this payment");
        }
        if (payment.status == TransactionStatus.SUCCESS) {
            return toResult(payment, "Payment already completed");
        }
        if (payment.status != TransactionStatus.FAILED) {
            markFailed(payment, request.razorpayPaymentId(),
                    request.reason() == null || request.reason().isBlank() ? "Payment failed or was cancelled by the customer" : request.reason());
        }
        return toResult(payment, "Payment failed. You can retry before the payment window expires.");
    }

    /**
     * Handles Razorpay webhooks. The raw payload signature is verified before anything is parsed,
     * and event ids are stored uniquely to guarantee idempotent processing.
     */
    @Transactional
    public String handleWebhook(String rawBody, String signature, String headerEventId) {
        razorpayClient.verifyWebhookSignature(rawBody, signature);
        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception e) {
            throw ApiException.badRequest("MALFORMED_WEBHOOK", "Webhook payload is not valid JSON");
        }
        String event = root.path("event").asText("");
        JsonNode payload = root.path("payload");
        String eventId = (headerEventId == null || headerEventId.isBlank()) ? null : headerEventId.trim();
        String outcome;
        switch (event) {
            case "payment.captured", "order.paid" -> outcome = handlePaymentCaptured(payload, eventId, rawBody);
            case "payment.failed" -> outcome = handlePaymentFailed(payload, eventId, rawBody);
            case "refund.processed", "refund.created", "refund.failed" -> outcome = handleRefundEvent(payload, eventId, rawBody);
            default -> outcome = "Event ignored: " + event;
        }
        return outcome;
    }

    private String handlePaymentCaptured(JsonNode payload, String headerEventId, String rawBody) {
        JsonNode entity = payload.path("payment").path("entity");
        String gatewayPaymentId = entity.path("id").asText(null);
        String gatewayOrderId = entity.path("order_id").asText(null);
        if (gatewayOrderId == null || gatewayOrderId.isBlank()) {
            return "Payment entity without order id - ignored";
        }
        Payment payment = paymentRepository.findByGatewayOrderIdForUpdate(gatewayOrderId).orElse(null);
        if (payment == null) {
            LOG.warnf("Webhook payment.captured for unknown Razorpay order %s", gatewayOrderId);
            return "Unknown order - ignored";
        }
        String eventId = eventId(headerEventId, "payment:" + gatewayPaymentId + ":captured", 160);
        if (paymentTransactionRepository.existsByGatewayEventId(eventId)) {
            return "Event already processed";
        }
        if (payment.status == TransactionStatus.SUCCESS && payment.order.paymentStatus == PaymentStatus.PAID) {
            addTxn(payment, PaymentTransactionType.WEBHOOK, gatewayPaymentId, payment.amount, "PROCESSED", eventId, rawBody);
            return "Payment already captured";
        }
        if (payment.order.status != OrderStatus.PENDING) {
            LOG.warnf("Webhook payment.captured for order %s in status %s - ignored", payment.order.orderNumber, payment.order.status);
            addTxn(payment, PaymentTransactionType.WEBHOOK, gatewayPaymentId, payment.amount, "IGNORED", eventId, rawBody);
            return "Order is not pending - ignored";
        }
        long gatewayAmountPaise = entity.path("amount").asLong(-1);
        if (gatewayAmountPaise >= 0 && gatewayAmountPaise != RazorpayClient.toPaise(payment.amount)) {
            LOG.warnf("Webhook amount mismatch for order %s: gateway=%d expected=%d", payment.order.orderNumber,
                    gatewayAmountPaise, RazorpayClient.toPaise(payment.amount));
            addTxn(payment, PaymentTransactionType.WEBHOOK, gatewayPaymentId, payment.amount, "AMOUNT_MISMATCH", eventId, rawBody);
            return "Amount mismatch";
        }
        String methodName = entity.path("method").asText(null);
        PaymentMethod method = mapGatewayMethod(methodName);
        markSuccess(payment, gatewayPaymentId, method, "Payment captured via webhook", eventId, rawBody);
        return "Payment captured";
    }

    private String handlePaymentFailed(JsonNode payload, String headerEventId, String rawBody) {
        JsonNode entity = payload.path("payment").path("entity");
        String gatewayPaymentId = entity.path("id").asText(null);
        String gatewayOrderId = entity.path("order_id").asText(null);
        if (gatewayOrderId == null || gatewayOrderId.isBlank()) {
            return "Payment entity without order id - ignored";
        }
        Payment payment = paymentRepository.findByGatewayOrderIdForUpdate(gatewayOrderId).orElse(null);
        if (payment == null) {
            return "Unknown order - ignored";
        }
        String eventId = eventId(headerEventId, "payment:" + gatewayPaymentId + ":failed", 160);
        if (paymentTransactionRepository.existsByGatewayEventId(eventId)) {
            return "Event already processed";
        }
        if (payment.status == TransactionStatus.SUCCESS) {
            addTxn(payment, PaymentTransactionType.WEBHOOK, gatewayPaymentId, payment.amount, "IGNORED", eventId, rawBody);
            return "Payment already captured - failure ignored";
        }
        String reason = entity.path("error").path("description").asText("Payment failed at gateway");
        if (payment.status != TransactionStatus.FAILED) {
            markFailed(payment, gatewayPaymentId, reason);
        }
        addTxn(payment, PaymentTransactionType.WEBHOOK, gatewayPaymentId, payment.amount, "PROCESSED", eventId, rawBody);
        return "Payment failure recorded";
    }

    private String handleRefundEvent(JsonNode payload, String headerEventId, String rawBody) {
        JsonNode entity = payload.path("refund").path("entity");
        String gatewayRefundId = entity.path("id").asText(null);
        String gatewayPaymentId = entity.path("payment_id").asText(null);
        String status = entity.path("status").asText("");
        String eventId = eventId(headerEventId, "refund:" + gatewayRefundId + ":" + status, 160);
        if (paymentTransactionRepository.existsByGatewayEventId(eventId)) {
            return "Event already processed";
        }
        String notes = entity.path("notes").path("reason").asText(null);
        refundService.handleGatewayRefundEvent(gatewayRefundId, gatewayPaymentId, status,
                "failed".equalsIgnoreCase(status) ? (notes == null ? "Refund failed at payment gateway" : notes) : null);
        Payment payment = gatewayPaymentId == null ? null : paymentRepository.find("gatewayPaymentId", gatewayPaymentId).firstResult();
        if (payment == null && gatewayRefundId != null) {
            com.ecommerce.entity.Refund refund = refundService.requireRefundByGatewayId(gatewayRefundId);
            if (refund != null && refund.payment != null) {
                payment = refund.payment;
            }
        }
        if (payment != null) {
            addTxn(payment, PaymentTransactionType.WEBHOOK, gatewayRefundId, payment.amount, "PROCESSED", eventId, rawBody);
        }
        return "Refund event processed";
    }

    /** Marks a payment successful: confirms the order, converts reserved stock into a sale and creates the shipment. */
    private void markSuccess(Payment payment, String gatewayPaymentId, PaymentMethod method, String note, String gatewayEventId, String rawPayload) {
        Instant now = Instant.now();
        Order order = payment.order;
        payment.status = TransactionStatus.SUCCESS;
        payment.gatewayPaymentId = gatewayPaymentId;
        payment.paidAt = now;
        payment.failureReason = null;
        if (method != null && method != PaymentMethod.COD) {
            payment.method = method;
        }
        order.paymentStatus = PaymentStatus.PAID;
        order.confirmedAt = order.confirmedAt == null ? now : order.confirmedAt;
        order.status = OrderStatus.CONFIRMED;
        order.paymentExpiresAt = null;

        Map<Long, Integer> qtyByProduct = new TreeMap<>();
        for (OrderItem item : order.items) {
            if (item.product != null) {
                qtyByProduct.merge(item.product.id, item.quantity, Integer::sum);
            }
        }
        for (Map.Entry<Long, Integer> entry : qtyByProduct.entrySet()) {
            int updated = inventoryRepository.confirmReservedSale(entry.getKey(), entry.getValue());
            if (updated == 0) {
                LOG.warnf("Reserved stock missing while confirming order %s product %d", order.orderNumber, entry.getKey());
            }
            Inventory fresh = inventoryRepository.reload(entry.getKey());
            com.ecommerce.entity.Product product = productRepository.findByIdOptional(entry.getKey()).orElse(null);
            InventoryTransaction txn = new InventoryTransaction();
            txn.product = product;
            txn.orderId = order.id;
            txn.type = InventoryTransactionType.SALE;
            txn.quantity = entry.getValue();
            txn.availableAfter = fresh != null ? fresh.availableStock : 0;
            txn.reservedAfter = fresh != null ? fresh.reservedStock : 0;
            txn.soldAfter = fresh != null ? fresh.soldStock : 0;
            txn.reason = "Payment confirmed for order " + order.orderNumber;
            txn.reference = order.orderNumber;
            inventoryTransactionRepository.persist(txn);
        }

        String payload = rawPayload;
        if (payload != null && payload.length() > 8000) {
            payload = payload.substring(0, 8000);
        }
        addTxn(payment, PaymentTransactionType.CAPTURE, gatewayPaymentId, payment.amount, "CAPTURED", gatewayEventId, payload);
        Shipment shipment = shipmentService.ensureShipment(order);
        shipment.estimatedDeliveryDate = order.estimatedDeliveryDate != null ? order.estimatedDeliveryDate : shipment.estimatedDeliveryDate;

        notificationService.notify(order.user, NotificationType.PAYMENT, "Payment successful",
                "We received " + order.currency + " " + payment.amount.toPlainString() + " for order " + order.orderNumber + ".",
                "/orders/" + order.id);
        notificationService.notify(order.user, NotificationType.ORDER, "Order " + order.orderNumber + " confirmed",
                "Your order is confirmed and will be prepared for dispatch.", "/orders/" + order.id);
        emailService.sendPaymentReceipt(order, payment.amount);
        auditService.log(order.user.id, "PAYMENT_SUCCESS", "Payment", String.valueOf(payment.id),
                "Payment of " + payment.amount + " confirmed for order " + order.orderNumber + " (" + note + ")");
    }

    private void markFailed(Payment payment, String gatewayPaymentId, String reason) {
        payment.status = TransactionStatus.FAILED;
        if (gatewayPaymentId != null) {
            payment.gatewayPaymentId = gatewayPaymentId;
        }
        payment.failureReason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        addTxn(payment, PaymentTransactionType.FAILURE, gatewayPaymentId, payment.amount, "FAILED", null, null);
        Order order = payment.order;
        notificationService.notify(order.user, NotificationType.PAYMENT, "Payment failed",
                "Your payment for order " + order.orderNumber + " could not be completed. You can retry before the payment window expires.",
                "/orders/" + order.id);
        auditService.log(order.user.id, "PAYMENT_FAILED", "Payment", String.valueOf(payment.id),
                "Payment failed for order " + order.orderNumber + ": " + payment.failureReason);
    }

    private PaymentResultResponse toResult(Payment payment, String message) {
        Order order = payment.order;
        return new PaymentResultResponse(
                payment.id,
                order.id,
                order.orderNumber,
                payment.status.name(),
                order.paymentStatus.name(),
                order.status.name(),
                Money.scale(payment.amount),
                payment.gatewayPaymentId,
                message);
    }

    @Transactional
    public Payment findByGatewayOrderId(String gatewayOrderId) {
        return paymentRepository.findByGatewayOrderId(gatewayOrderId).orElse(null);
    }

    private PaymentMethod mapGatewayMethod(String gatewayMethod) {
        if (gatewayMethod == null) {
            return null;
        }
        return switch (gatewayMethod.toLowerCase(Locale.ROOT)) {
            case "upi" -> PaymentMethod.UPI;
            case "card" -> PaymentMethod.CREDIT_CARD;
            case "netbanking" -> PaymentMethod.NET_BANKING;
            case "wallet" -> PaymentMethod.WALLET;
            default -> null;
        };
    }

    private void addTxn(Payment payment, PaymentTransactionType type, String gatewayTxnId, BigDecimal amount,
                        String status, String gatewayEventId, String rawPayload) {
        PaymentTransaction txn = new PaymentTransaction();
        txn.payment = payment;
        txn.transactionType = type;
        txn.gatewayTransactionId = gatewayTxnId != null && gatewayTxnId.length() > 120 ? gatewayTxnId.substring(0, 120) : gatewayTxnId;
        txn.gatewayEventId = gatewayEventId;
        txn.amount = Money.scale(amount);
        txn.status = status;
        if (rawPayload != null) {
            txn.rawPayload = rawPayload.length() > 8000 ? rawPayload.substring(0, 8000) : rawPayload;
        }
        paymentTransactionRepository.persist(txn);
    }

    private static String eventId(String headerEventId, String fallback, int maxLength) {
        String id = headerEventId != null && !headerEventId.isBlank() ? headerEventId : fallback;
        return id.length() > maxLength ? id.substring(0, maxLength) : id;
    }
}
