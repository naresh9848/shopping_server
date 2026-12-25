package com.ecommerce.service;

import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.ProductVariant;
import com.ecommerce.entity.ShippingMethod;
import com.ecommerce.enums.ProductStatus;
import com.ecommerce.enums.VariantType;
import com.ecommerce.util.Money;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Server-side pricing engine. The frontend never supplies prices or totals: every cart, checkout,
 * order and payment amount is derived here from persisted product data.
 *
 * <p>Definitions used across the API:
 * <ul>
 *   <li><b>productTotal</b> = sum(MRP &times; quantity)</li>
 *   <li><b>productDiscount</b> = productTotal - subtotal</li>
 *   <li><b>subtotal</b> = sum(unit selling price &times; quantity, including variant adjustments)</li>
 *   <li><b>couponDiscount</b> = coupon reduction allocated proportionally across lines</li>
 *   <li><b>taxableAmount</b> = subtotal - couponDiscount</li>
 *   <li><b>taxAmount</b> = sum(line taxable amount &times; tax%)</li>
 *   <li><b>shippingAmount</b> = method charge, or 0 when the free-shipping threshold is reached</li>
 *   <li><b>grandTotal</b> = taxableAmount + taxAmount + shippingAmount</li>
 * </ul>
 */
@ApplicationScoped
public class PricingService {

    /** A cart/checkout line priced from current product data. */
    public record PricedLine(
            Product product,
            Long productId,
            Long categoryId,
            String productName,
            String sku,
            String imageUrl,
            String size,
            String color,
            BigDecimal mrp,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal taxPercentage,
            BigDecimal lineTotal,
            BigDecimal productDiscount,
            int availableStock,
            boolean inStock,
            boolean available,
            String availabilityMessage) {
    }

    public record LineTax(
            PricedLine line,
            BigDecimal couponDiscount,
            BigDecimal taxAmount,
            BigDecimal finalLineTotal) {
    }

    public record PricingTotals(
            List<PricedLine> lines,
            List<LineTax> lineTaxes,
            int totalItems,
            BigDecimal productTotal,
            BigDecimal productDiscount,
            BigDecimal subtotal,
            BigDecimal couponDiscount,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal grandTotal) {
    }

    public BigDecimal variantAdjustment(Product product, String size, String color) {
        if (product == null || product.variants == null) {
            return Money.ZERO;
        }
        BigDecimal adjustment = BigDecimal.ZERO;
        for (ProductVariant variant : product.variants) {
            if (variant.variantType == VariantType.SIZE && size != null && variant.value.equalsIgnoreCase(size)) {
                adjustment = adjustment.add(Money.nullToZero(variant.priceAdjustment));
            } else if (variant.variantType == VariantType.COLOR && color != null && variant.value.equalsIgnoreCase(color)) {
                adjustment = adjustment.add(Money.nullToZero(variant.priceAdjustment));
            }
        }
        return Money.scale(adjustment);
    }

    public BigDecimal unitPrice(Product product, String size, String color) {
        BigDecimal price = product.sellingPrice().add(variantAdjustment(product, size, color));
        return Money.scale(Money.max(price, BigDecimal.ZERO));
    }

    public PricedLine priceLine(Product product, String size, String color, int quantity) {
        BigDecimal mrp = Money.scale(product.price);
        BigDecimal unitPrice = unitPrice(product, size, color);
        BigDecimal lineTotal = Money.scale(unitPrice.multiply(BigDecimal.valueOf(quantity)));
        BigDecimal mrpTotal = Money.scale(mrp.multiply(BigDecimal.valueOf(quantity)));
        BigDecimal discount = Money.max(Money.subtract(mrpTotal, lineTotal), Money.ZERO);
        BigDecimal taxPercentage = Money.nullToZero(product.taxPercentage);

        boolean productActive = product.deletedAt == null
                && product.status == ProductStatus.ACTIVE
                && product.category != null
                && product.category.deletedAt == null
                && product.category.enabled;
        int available = product.inventory == null ? 0 : product.inventory.availableStock;
        boolean inStock = available > 0;
        String message = null;
        if (!productActive) {
            message = "This product is no longer available";
        } else if (available <= 0) {
            message = "Out of stock";
        } else if (available < quantity) {
            message = "Only " + available + " left in stock";
        }
        boolean availableForQty = productActive && available >= quantity;

        return new PricedLine(product, product.id, product.category != null ? product.category.id : null,
                product.name, product.sku, primaryImage(product), normalize(size), normalize(color),
                mrp, unitPrice, quantity, taxPercentage, lineTotal, discount, available, inStock, availableForQty, message);
    }

    /**
     * Calculates all order totals. {@code couponDiscount} must already be validated against the lines
     * (see {@code CouponService}) and must not exceed the lines subtotal.
     */
    public PricingTotals calculate(List<PricedLine> lines, BigDecimal couponDiscount, ShippingMethod method) {
        BigDecimal productTotal = Money.ZERO;
        BigDecimal subtotal = Money.ZERO;
        int totalItems = 0;
        for (PricedLine line : lines) {
            productTotal = productTotal.add(Money.scale(line.mrp().multiply(BigDecimal.valueOf(line.quantity()))));
            subtotal = subtotal.add(line.lineTotal());
            totalItems += line.quantity();
        }
        productTotal = Money.scale(productTotal);
        subtotal = Money.scale(subtotal);
        BigDecimal productDiscount = Money.max(Money.subtract(productTotal, subtotal), Money.ZERO);
        BigDecimal coupon = couponDiscount == null ? Money.ZERO : Money.scale(couponDiscount);
        if (coupon.compareTo(subtotal) > 0) {
            coupon = subtotal;
        }

        // Allocate the coupon proportionally to line totals; the last line absorbs rounding differences.
        List<LineTax> lineTaxes = new ArrayList<>();
        BigDecimal allocated = Money.ZERO;
        BigDecimal taxAmount = Money.ZERO;
        int lastWithValue = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).lineTotal().signum() > 0) {
                lastWithValue = i;
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            PricedLine line = lines.get(i);
            BigDecimal lineCoupon;
            if (subtotal.signum() <= 0 || coupon.signum() <= 0 || line.lineTotal().signum() <= 0) {
                lineCoupon = Money.ZERO;
            } else if (i == lastWithValue) {
                lineCoupon = Money.subtract(coupon, allocated);
            } else {
                lineCoupon = coupon.multiply(line.lineTotal()).divide(subtotal, 2, RoundingMode.HALF_UP);
                allocated = allocated.add(lineCoupon);
            }
            BigDecimal taxable = Money.subtract(line.lineTotal(), lineCoupon);
            BigDecimal lineTax = Money.percent(taxable, line.taxPercentage());
            taxAmount = taxAmount.add(lineTax);
            lineTaxes.add(new LineTax(line, lineCoupon, lineTax, Money.sum(taxable, lineTax)));
        }
        taxAmount = Money.scale(taxAmount);
        BigDecimal taxableAmount = Money.subtract(subtotal, coupon);
        BigDecimal shipping = shippingFor(method, taxableAmount);
        BigDecimal grandTotal = Money.sum(Money.sum(taxableAmount, taxAmount), shipping);

        return new PricingTotals(lines, lineTaxes, totalItems, productTotal, productDiscount, subtotal, coupon,
                taxableAmount, taxAmount, shipping, grandTotal);
    }

    /** Shipping charge for a method given the post-discount taxable amount. */
    public BigDecimal shippingFor(ShippingMethod method, BigDecimal taxableAmount) {
        if (method == null) {
            return Money.ZERO;
        }
        BigDecimal threshold = method.freeShippingThreshold;
        if (threshold != null && taxableAmount != null && taxableAmount.compareTo(threshold) >= 0) {
            return Money.ZERO;
        }
        return Money.scale(method.baseCharge);
    }

    public static String primaryImage(Product product) {
        if (product == null || product.images == null || product.images.isEmpty()) {
            return null;
        }
        for (ProductImage image : product.images) {
            if (image.primary) {
                return image.url;
            }
        }
        return product.images.get(0).url;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
