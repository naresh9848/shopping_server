package com.ecommerce.dto.cart;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public final class CartDtos {

    private CartDtos() {
    }

    public record AddToCartRequest(
            @NotNull(message = "Product is required")
            Long productId,

            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 99, message = "Quantity cannot exceed 99")
            int quantity,

            @Size(max = 60, message = "Size value is too long")
            String size,

            @Size(max = 60, message = "Color value is too long")
            String color) {
    }

    public record UpdateCartItemRequest(
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 99, message = "Quantity cannot exceed 99")
            int quantity) {
    }

    public record MergeCartRequest(
            @NotBlank(message = "Guest cart token is required")
            String guestToken) {
    }

    public record CartItemResponse(
            Long id,
            Long productId,
            String productName,
            String slug,
            String sku,
            String imageUrl,
            String size,
            String color,
            BigDecimal mrp,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            int availableStock,
            boolean inStock,
            boolean available,
            String availabilityMessage,
            BigDecimal taxPercentage) {
    }

    public record CartResponse(
            String guestToken,
            List<CartItemResponse> items,
            int totalItems,
            BigDecimal productTotal,
            BigDecimal productDiscount,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal estimatedShipping,
            BigDecimal estimatedTotal,
            boolean hasUnavailableItems) {
    }

    public record WishlistItemResponse(
            Long id,
            com.ecommerce.dto.catalog.CatalogDtos.ProductSummaryResponse product,
            java.time.Instant addedAt) {
    }

    public record WishlistResponse(
            List<WishlistItemResponse> items,
            int totalItems) {
    }
}
