package com.ecommerce.service;

import com.ecommerce.dto.admin.AdminDtos.ShippingMethodRequest;
import com.ecommerce.dto.admin.AdminDtos.ShippingMethodResponse;
import com.ecommerce.dto.checkout.CheckoutDtos.ShippingMethodOption;
import com.ecommerce.entity.ShippingMethod;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.ShippingMethodRepository;
import com.ecommerce.util.Money;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@ApplicationScoped
public class ShippingService {

    @Inject
    ShippingMethodRepository shippingMethodRepository;

    @Inject
    PricingService pricingService;

    @Transactional
    public List<ShippingMethodOption> activeOptions(BigDecimal taxableAmount) {
        return shippingMethodRepository.findActive().stream()
                .sorted(Comparator.comparingInt((ShippingMethod m) -> m.sortOrder).thenComparing(m -> m.baseCharge))
                .map(m -> toOption(m, taxableAmount))
                .toList();
    }

    @Transactional
    public ShippingMethodOption optionFor(ShippingMethod method, BigDecimal taxableAmount) {
        return toOption(method, taxableAmount);
    }

    @Transactional
    public ShippingMethod requireActiveByCode(String code) {
        if (code == null || code.isBlank()) {
            throw ApiException.badRequest("SHIPPING_METHOD_REQUIRED", "Please select a shipping method");
        }
        ShippingMethod method = shippingMethodRepository.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> ApiException.badRequest("INVALID_SHIPPING_METHOD", "Selected shipping method is not available"));
        if (!method.active) {
            throw ApiException.badRequest("INVALID_SHIPPING_METHOD", "Selected shipping method is not available");
        }
        return method;
    }

    @Transactional
    public ShippingMethod defaultActive() {
        return shippingMethodRepository.findActive().stream()
                .sorted(Comparator.comparingInt((ShippingMethod m) -> m.sortOrder).thenComparing(m -> m.baseCharge))
                .findFirst().orElse(null);
    }

    private ShippingMethodOption toOption(ShippingMethod m, BigDecimal taxableAmount) {
        BigDecimal threshold = m.freeShippingThreshold;
        boolean freeApplied = taxableAmount != null && threshold != null && taxableAmount.compareTo(threshold) >= 0;
        BigDecimal effective = taxableAmount == null ? Money.scale(m.baseCharge)
                : pricingService.shippingFor(m, taxableAmount);
        LocalDate estimated = LocalDate.now().plusDays(Math.max(0, m.estimatedDaysMax));
        return new ShippingMethodOption(m.id, m.name, m.code, m.description, Money.scale(m.baseCharge),
                threshold == null ? null : Money.scale(threshold), m.estimatedDaysMin, m.estimatedDaysMax, m.active,
                m.sortOrder, effective, freeApplied, estimated);
    }

    // ---- Admin CRUD ----------------------------------------------------------

    @Transactional
    public List<ShippingMethodResponse> adminList() {
        return shippingMethodRepository.findAllOrdered().stream().map(this::toResponse).toList();
    }

    @Transactional
    public ShippingMethodResponse create(ShippingMethodRequest request) {
        String code = validate(request, null);
        ShippingMethod method = new ShippingMethod();
        method.code = code;
        apply(method, request);
        shippingMethodRepository.persist(method);
        return toResponse(method);
    }

    @Transactional
    public ShippingMethodResponse update(Long id, ShippingMethodRequest request) {
        ShippingMethod method = shippingMethodRepository.findByIdOptional(id)
                .orElseThrow(() -> ApiException.notFound("SHIPPING_METHOD_NOT_FOUND", "Shipping method not found"));
        String code = validate(request, id);
        method.code = code;
        apply(method, request);
        return toResponse(method);
    }

    @Transactional
    public void delete(Long id) {
        ShippingMethod method = shippingMethodRepository.findByIdOptional(id)
                .orElseThrow(() -> ApiException.notFound("SHIPPING_METHOD_NOT_FOUND", "Shipping method not found"));
        long activeCount = shippingMethodRepository.findActive().size();
        if (method.active && activeCount <= 1) {
            throw ApiException.conflict("LAST_SHIPPING_METHOD", "At least one active shipping method is required");
        }
        shippingMethodRepository.delete(method);
    }

    private String validate(ShippingMethodRequest request, Long excludeId) {
        String code = request.code().trim().toUpperCase();
        if (shippingMethodRepository.existsByCode(code, excludeId)) {
            throw ApiException.conflict("SHIPPING_CODE_EXISTS", "A shipping method with this code already exists");
        }
        if (request.estimatedDaysMax() < request.estimatedDaysMin()) {
            throw ApiException.badRequest("INVALID_DELIVERY_DAYS", "Maximum delivery days cannot be less than minimum delivery days");
        }
        return code;
    }

    private void apply(ShippingMethod method, ShippingMethodRequest request) {
        method.name = request.name().trim();
        method.description = request.description();
        method.baseCharge = Money.scale(request.baseCharge());
        method.freeShippingThreshold = request.freeShippingThreshold() == null ? null : Money.scale(request.freeShippingThreshold());
        method.estimatedDaysMin = request.estimatedDaysMin();
        method.estimatedDaysMax = request.estimatedDaysMax();
        method.active = request.active() == null || request.active();
        method.sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
    }

    public ShippingMethodResponse toResponse(ShippingMethod method) {
        return new ShippingMethodResponse(
                method.id,
                method.name,
                method.code,
                method.description,
                Money.scale(method.baseCharge),
                method.freeShippingThreshold == null ? null : Money.scale(method.freeShippingThreshold),
                method.estimatedDaysMin,
                method.estimatedDaysMax,
                method.active,
                method.sortOrder,
                method.createdAt,
                method.updatedAt);
    }
}
