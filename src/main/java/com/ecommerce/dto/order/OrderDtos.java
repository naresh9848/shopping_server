package com.ecommerce.dto.order;

import com.ecommerce.dto.payment.PaymentDtos.PaymentResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemResponse(
            Long id,
            Long productId,
            String productName,
            String sku,
            String imageUrl,
            String size,
            String color,
            BigDecimal mrp,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal taxPercentage,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal couponDiscount,
            BigDecimal lineTotal,
            BigDecimal finalLineTotal) {
    }

    public record OrderSummaryResponse(
            Long id,
            String orderNumber,
            String status,
            String paymentStatus,
            String paymentMethod,
            BigDecimal grandTotal,
            int totalItems,
            String firstItemImage,
            String firstItemName,
            String firstItemSku,
            Instant placedAt,
            LocalDate estimatedDeliveryDate,
            boolean cancellable,
            boolean returnable,
            boolean returnRequested) {
    }

    public record AddressSnapshot(
            String fullName,
            String phone,
            String line1,
            String line2,
            String city,
            String state,
            String postalCode,
            String country) {
    }

    public record OrderDetailResponse(
            Long id,
            String orderNumber,
            Long userId,
            String customerName,
            String customerEmail,
            String customerPhone,
            String status,
            String paymentStatus,
            String paymentMethod,
            BigDecimal productTotal,
            BigDecimal productDiscount,
            BigDecimal subtotal,
            String couponCode,
            BigDecimal couponDiscount,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal grandTotal,
            String currency,
            String shippingMethodCode,
            String shippingMethodName,
            LocalDate estimatedDeliveryDate,
            AddressSnapshot shippingAddress,
            String customerNote,
            String cancelReason,
            Instant placedAt,
            Instant confirmedAt,
            Instant deliveredAt,
            Instant cancelledAt,
            Instant paymentExpiresAt,
            List<OrderItemResponse> items,
            List<PaymentResponse> payments,
            ShipmentInfo shipment,
            Long activeReturnId,
            String activeReturnStatus,
            boolean cancellable,
            boolean returnable,
            boolean canPayNow,
            Instant createdAt) {
    }

    public record ShipmentInfo(
            Long id,
            String shipmentNumber,
            String carrier,
            String trackingNumber,
            String status,
            Long deliveryPartnerId,
            String deliveryPartnerName,
            String deliveryPartnerPhone,
            LocalDate estimatedDeliveryDate,
            Instant shippedAt,
            Instant deliveredAt,
            String deliveryNotes) {
    }

    public record TrackingEventResponse(
            String status,
            String location,
            String remarks,
            Instant eventTime) {
    }

    public record OrderTrackingResponse(
            Long orderId,
            String orderNumber,
            String orderStatus,
            String paymentStatus,
            String paymentMethod,
            String shipmentStatus,
            String shipmentNumber,
            String carrier,
            String trackingNumber,
            String deliveryPartnerName,
            String deliveryPartnerPhone,
            LocalDate estimatedDeliveryDate,
            Instant placedAt,
            Instant shippedAt,
            Instant deliveredAt,
            AddressSnapshot shippingAddress,
            List<OrderItemResponse> items,
            List<TrackingEventResponse> events) {
    }

    public record CancelOrderRequest(
            @NotBlank(message = "Please provide a cancellation reason")
            @Size(max = 500, message = "Reason must be at most 500 characters")
            String reason) {
    }

    public record CreateReturnRequest(
            @NotBlank(message = "Please select a return reason")
            @Size(max = 150, message = "Reason must be at most 150 characters")
            String reason,

            @Size(max = 1000, message = "Description must be at most 1000 characters")
            String description) {
    }

    public record RefundResponse(
            Long id,
            Long returnId,
            Long orderId,
            String orderNumber,
            Long paymentId,
            BigDecimal amount,
            String reason,
            String status,
            String gatewayRefundId,
            String failureReason,
            Instant processedAt,
            Instant createdAt) {
    }

    public record ReturnResponse(
            Long id,
            String returnNumber,
            Long orderId,
            String orderNumber,
            Long userId,
            String customerName,
            String customerEmail,
            String reason,
            String description,
            String status,
            BigDecimal refundAmount,
            String adminNotes,
            Instant requestedAt,
            Instant processedAt,
            Instant createdAt,
            RefundResponse refund) {
    }
}
