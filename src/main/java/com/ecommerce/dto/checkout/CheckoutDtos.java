package com.ecommerce.dto.checkout;

import com.ecommerce.dto.cart.CartDtos.CartItemResponse;
import com.ecommerce.enums.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class CheckoutDtos {

    private CheckoutDtos() {
    }

    public record CheckoutValidateRequest(
            Long addressId,
            @Size(max = 40, message = "Shipping method code is too long")
            String shippingMethodCode,
            @Size(max = 40, message = "Coupon code is too long")
            String couponCode) {
    }

    public record ShippingMethodOption(
            Long id,
            String name,
            String code,
            String description,
            BigDecimal baseCharge,
            BigDecimal freeShippingThreshold,
            int estimatedDaysMin,
            int estimatedDaysMax,
            boolean active,
            int sortOrder,
            BigDecimal effectiveCharge,
            boolean freeApplied,
            LocalDate estimatedDeliveryDate) {
    }

    public record CheckoutSummaryResponse(
            List<CartItemResponse> items,
            int totalItems,
            BigDecimal productTotal,
            BigDecimal productDiscount,
            BigDecimal subtotal,
            String couponCode,
            BigDecimal couponDiscount,
            boolean couponApplied,
            String couponMessage,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal grandTotal,
            String shippingMethodCode,
            String shippingMethodName,
            LocalDate estimatedDeliveryDate,
            Long addressId,
            boolean addressValid,
            List<ShippingMethodOption> shippingMethods,
            List<String> warnings) {
    }

    public record PlaceOrderRequest(
            @NotNull(message = "Delivery address is required")
            Long addressId,

            @NotBlank(message = "Shipping method is required")
            @Size(max = 40, message = "Shipping method code is too long")
            String shippingMethodCode,

            @Size(max = 40, message = "Coupon code is too long")
            String couponCode,

            @NotNull(message = "Payment method is required")
            PaymentMethod paymentMethod,

            @Size(max = 500, message = "Order note must be at most 500 characters")
            String customerNote) {
    }

    public record PlaceOrderResponse(
            Long orderId,
            String orderNumber,
            String status,
            String paymentStatus,
            String paymentMethod,
            BigDecimal grandTotal,
            boolean requiresPayment) {
    }
}
