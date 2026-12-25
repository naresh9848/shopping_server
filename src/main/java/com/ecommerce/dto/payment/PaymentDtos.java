package com.ecommerce.dto.payment;

import com.ecommerce.enums.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record CreatePaymentRequest(
            @NotNull(message = "Order id is required")
            Long orderId) {
    }

    public record PaymentInitResponse(
            Long paymentId,
            Long orderId,
            String orderNumber,
            String gatewayOrderId,
            BigDecimal amount,
            String currency,
            String keyId,
            boolean mock,
            String mockPaymentId,
            String mockSignature,
            String status,
            String description,
            String customerName,
            String customerEmail,
            String customerPhone) {
    }

    public record VerifyPaymentRequest(
            @NotBlank(message = "Razorpay order id is required")
            String razorpayOrderId,

            @NotBlank(message = "Razorpay payment id is required")
            String razorpayPaymentId,

            @NotBlank(message = "Razorpay signature is required")
            String razorpaySignature,

            PaymentMethod method) {
    }

    public record PaymentFailureRequest(
            @NotBlank(message = "Razorpay order id is required")
            String razorpayOrderId,

            String razorpayPaymentId,

            @Size(max = 500, message = "Reason must be at most 500 characters")
            String reason) {
    }

    public record PaymentResultResponse(
            Long paymentId,
            Long orderId,
            String orderNumber,
            String paymentStatus,
            String orderPaymentStatus,
            String orderStatus,
            BigDecimal amount,
            String gatewayPaymentId,
            String message) {
    }

    public record PaymentResponse(
            Long id,
            Long orderId,
            String orderNumber,
            String gateway,
            String gatewayOrderId,
            String gatewayPaymentId,
            BigDecimal amount,
            String currency,
            String status,
            String method,
            BigDecimal refundedAmount,
            String failureReason,
            Instant paidAt,
            Instant createdAt) {
    }
}
