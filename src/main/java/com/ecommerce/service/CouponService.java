package com.ecommerce.service;

import com.ecommerce.dto.admin.AdminDtos.CouponRequest;
import com.ecommerce.dto.admin.AdminDtos.CouponResponse;
import com.ecommerce.entity.Coupon;
import com.ecommerce.entity.CouponUsage;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.User;
import com.ecommerce.enums.DiscountType;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.CouponRepository;
import com.ecommerce.repository.CouponUsageRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.service.PricingService.PricedLine;
import com.ecommerce.util.Money;
import com.ecommerce.util.PageResponse;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@ApplicationScoped
public class CouponService {

    @Inject
    CouponRepository couponRepository;

    @Inject
    CouponUsageRepository couponUsageRepository;

    @Inject
    OrderRepository orderRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    CategoryRepository categoryRepository;

    /** Result of evaluating a coupon code against a cart. Never throws for invalid codes. */
    public record CouponEvaluation(Coupon coupon, String code, BigDecimal discount, boolean applied, String message) {
        public static CouponEvaluation none(String message) {
            return new CouponEvaluation(null, null, Money.ZERO, false, message);
        }
    }

    /** Evaluates a coupon against priced lines for a user. Invalid codes produce {@code applied=false} with a reason. */
    @Transactional
    public CouponEvaluation evaluate(Long userId, List<PricedLine> lines, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return new CouponEvaluation(null, null, Money.ZERO, false, null);
        }
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        Coupon coupon = couponRepository.findByCode(code).orElse(null);
        if (coupon == null || coupon.deletedAt != null) {
            return CouponEvaluation.none("Coupon code is invalid");
        }
        Instant now = Instant.now();
        if (!coupon.active) {
            return CouponEvaluation.none("This coupon is no longer active");
        }
        if (now.isBefore(coupon.startDate)) {
            return CouponEvaluation.none("This coupon is not active yet");
        }
        if (now.isAfter(coupon.endDate)) {
            return CouponEvaluation.none("This coupon has expired");
        }
        if (coupon.usageLimit != null && couponUsageRepository.countByCouponId(coupon.id) >= coupon.usageLimit) {
            return CouponEvaluation.none("This coupon has reached its usage limit");
        }
        if (userId != null && couponUsageRepository.countByCouponIdAndUserId(coupon.id, userId) >= coupon.perCustomerLimit) {
            return CouponEvaluation.none("You have already used this coupon the maximum number of times");
        }
        if (coupon.firstOrderOnly) {
            long previous = orderRepository.count("user.id = ?1 and status <> ?2 and deletedAt is null",
                    userId, OrderStatus.CANCELLED);
            if (previous > 0) {
                return CouponEvaluation.none("This coupon is valid only on your first order");
            }
        }
        boolean scoped = !coupon.productIds.isEmpty() || !coupon.categoryIds.isEmpty();
        BigDecimal eligibleSubtotal = Money.ZERO;
        for (PricedLine line : lines) {
            if (!scoped || eligible(line, coupon)) {
                eligibleSubtotal = eligibleSubtotal.add(line.lineTotal());
            }
        }
        if (scoped && eligibleSubtotal.signum() <= 0) {
            return CouponEvaluation.none("This coupon is not applicable to the items in your cart");
        }
        BigDecimal minOrder = Money.nullToZero(coupon.minOrderAmount);
        if (eligibleSubtotal.compareTo(minOrder) < 0) {
            return new CouponEvaluation(coupon, code, Money.ZERO, false,
                    "Add items worth " + Money.subtract(minOrder, eligibleSubtotal).toPlainString()
                            + " more to use this coupon (minimum order " + minOrder.toPlainString() + ")");
        }
        BigDecimal discount;
        if (coupon.discountType == DiscountType.PERCENTAGE) {
            discount = eligibleSubtotal.multiply(coupon.discountValue).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            if (coupon.maxDiscountAmount != null) {
                discount = Money.min(discount, coupon.maxDiscountAmount);
            }
        } else {
            discount = Money.min(Money.scale(coupon.discountValue), eligibleSubtotal);
        }
        discount = Money.min(Money.scale(discount), eligibleSubtotal);
        if (discount.signum() <= 0) {
            return CouponEvaluation.none("This coupon does not apply to your cart");
        }
        return new CouponEvaluation(coupon, code, discount, true, "Coupon applied successfully");
    }

    private boolean eligible(PricedLine line, Coupon coupon) {
        if (coupon.productIds.contains(line.productId())) {
            return true;
        }
        return line.categoryId() != null && coupon.categoryIds.contains(line.categoryId());
    }

    @Transactional
    public void recordUsage(Coupon coupon, User user, Order order, BigDecimal discount) {
        CouponUsage usage = new CouponUsage();
        usage.coupon = coupon;
        usage.user = user;
        usage.orderId = order.id;
        usage.discountAmount = Money.scale(discount);
        couponUsageRepository.persist(usage);
    }

    @Transactional
    public void releaseUsage(Long orderId) {
        couponUsageRepository.deleteByOrderId(orderId);
    }

    // ---- Admin CRUD ----------------------------------------------------------

    @Transactional
    public PageResponse<CouponResponse> adminList(String q, Boolean active, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = couponRepository.search(q, active);
        long total = query.count();
        List<CouponResponse> content = query.page(Page.of(safePage, safeSize)).list().stream().map(this::toResponse).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    @Transactional
    public CouponResponse adminGet(Long id) {
        Coupon coupon = requireCoupon(id);
        return toResponse(coupon);
    }

    @Transactional
    public CouponResponse create(CouponRequest request, Long adminId) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (couponRepository.existsByCode(code, null)) {
            throw ApiException.conflict("COUPON_CODE_EXISTS", "A coupon with this code already exists");
        }
        Coupon coupon = new Coupon();
        coupon.code = code;
        coupon.createdBy = adminId;
        apply(coupon, request);
        couponRepository.persist(coupon);
        return toResponse(coupon);
    }

    @Transactional
    public CouponResponse update(Long id, CouponRequest request) {
        Coupon coupon = requireCoupon(id);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (couponRepository.existsByCode(code, id)) {
            throw ApiException.conflict("COUPON_CODE_EXISTS", "A coupon with this code already exists");
        }
        coupon.code = code;
        apply(coupon, request);
        return toResponse(coupon);
    }

    @Transactional
    public CouponResponse setActive(Long id, boolean active) {
        Coupon coupon = requireCoupon(id);
        coupon.active = active;
        return toResponse(coupon);
    }

    @Transactional
    public void delete(Long id) {
        Coupon coupon = requireCoupon(id);
        Instant now = Instant.now();
        coupon.deletedAt = now;
        coupon.active = false;
        String suffix = "-DEL" + coupon.id;
        coupon.code = (coupon.code.length() > 40 - suffix.length() ? coupon.code.substring(0, 40 - suffix.length()) : coupon.code) + suffix;
    }

    @Transactional
    public Coupon requireCoupon(Long id) {
        return couponRepository.findByIdNotDeleted(id)
                .orElseThrow(() -> ApiException.notFound("COUPON_NOT_FOUND", "Coupon not found"));
    }

    private void apply(Coupon coupon, CouponRequest request) {
        if (!request.endDate().isAfter(request.startDate())) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "End date must be after the start date");
        }
        if (request.discountType() == DiscountType.PERCENTAGE && request.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ApiException.badRequest("INVALID_DISCOUNT", "Percentage discount cannot exceed 100%");
        }
        coupon.description = request.description();
        coupon.discountType = request.discountType();
        coupon.discountValue = Money.scale(request.discountValue());
        coupon.minOrderAmount = request.minOrderAmount() == null ? Money.ZERO : Money.scale(request.minOrderAmount());
        coupon.maxDiscountAmount = request.maxDiscountAmount() == null ? null : Money.scale(request.maxDiscountAmount());
        coupon.startDate = request.startDate();
        coupon.endDate = request.endDate();
        coupon.usageLimit = request.usageLimit();
        coupon.perCustomerLimit = request.perCustomerLimit() == null ? 1 : request.perCustomerLimit();
        coupon.firstOrderOnly = Boolean.TRUE.equals(request.firstOrderOnly());
        coupon.active = request.active() == null || request.active();

        Set<Long> products = new HashSet<>();
        if (request.productIds() != null) {
            for (Long productId : request.productIds()) {
                if (productId == null || productRepository.findByIdNotDeleted(productId).isEmpty()) {
                    throw ApiException.badRequest("INVALID_PRODUCT", "One or more selected products do not exist");
                }
                products.add(productId);
            }
        }
        Set<Long> categories = new HashSet<>();
        if (request.categoryIds() != null) {
            for (Long categoryId : request.categoryIds()) {
                if (categoryId == null || categoryRepository.findByIdNotDeleted(categoryId).isEmpty()) {
                    throw ApiException.badRequest("INVALID_CATEGORY", "One or more selected categories do not exist");
                }
                categories.add(categoryId);
            }
        }
        coupon.productIds.clear();
        coupon.productIds.addAll(products);
        coupon.categoryIds.clear();
        coupon.categoryIds.addAll(categories);
    }

    public CouponResponse toResponse(Coupon coupon) {
        Instant now = Instant.now();
        boolean currentlyValid = coupon.deletedAt == null && coupon.active && !now.isBefore(coupon.startDate) && !now.isAfter(coupon.endDate)
                && (coupon.usageLimit == null || couponUsageRepository.countByCouponId(coupon.id) < coupon.usageLimit);
        return new CouponResponse(
                coupon.id,
                coupon.code,
                coupon.description,
                coupon.discountType.name(),
                Money.scale(coupon.discountValue),
                Money.scale(coupon.minOrderAmount),
                coupon.maxDiscountAmount == null ? null : Money.scale(coupon.maxDiscountAmount),
                coupon.startDate,
                coupon.endDate,
                coupon.usageLimit,
                coupon.perCustomerLimit,
                coupon.firstOrderOnly,
                coupon.active,
                couponUsageRepository.countByCouponId(coupon.id),
                coupon.productIds.stream().sorted().toList(),
                coupon.categoryIds.stream().sorted().toList(),
                currentlyValid,
                coupon.createdAt);
    }
}
