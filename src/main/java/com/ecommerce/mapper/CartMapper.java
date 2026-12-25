package com.ecommerce.mapper;

import com.ecommerce.dto.cart.CartDtos.CartItemResponse;
import com.ecommerce.dto.cart.CartDtos.CartResponse;
import com.ecommerce.entity.ShippingMethod;
import com.ecommerce.service.PricingService;
import com.ecommerce.service.PricingService.PricedLine;
import com.ecommerce.service.PricingService.PricingTotals;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.util.List;

@ApplicationScoped
public class CartMapper {

    @Inject
    PricingService pricingService;

    public record CartLine(Long itemId, PricedLine line) {
    }

    public CartItemResponse toItemResponse(CartLine cartLine) {
        PricedLine line = cartLine.line();
        return new CartItemResponse(
                cartLine.itemId(),
                line.productId(),
                line.productName(),
                line.product().slug,
                line.sku(),
                line.imageUrl(),
                line.size(),
                line.color(),
                line.mrp(),
                line.unitPrice(),
                line.quantity(),
                line.lineTotal(),
                line.availableStock(),
                line.inStock(),
                line.available(),
                line.availabilityMessage(),
                line.taxPercentage());
    }

    public CartResponse toCartResponse(String guestToken, List<CartLine> cartLines, ShippingMethod defaultMethod) {
        List<PricedLine> pricedLines = cartLines.stream().map(CartLine::line).toList();
        PricingTotals totals = pricingService.calculate(pricedLines, BigDecimal.ZERO, defaultMethod);
        List<CartItemResponse> items = cartLines.stream().map(this::toItemResponse).toList();
        int totalItems = items.stream().mapToInt(CartItemResponse::quantity).sum();
        boolean hasUnavailable = cartLines.stream().anyMatch(c -> !c.line().available());
        return new CartResponse(
                guestToken,
                items,
                totalItems,
                totals.productTotal(),
                totals.productDiscount(),
                totals.subtotal(),
                totals.taxAmount(),
                totals.shippingAmount(),
                totals.grandTotal(),
                hasUnavailable);
    }
}
