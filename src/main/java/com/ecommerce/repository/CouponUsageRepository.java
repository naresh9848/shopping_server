package com.ecommerce.repository;

import com.ecommerce.entity.CouponUsage;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class CouponUsageRepository implements PanacheRepository<CouponUsage> {

    public long countByCouponId(Long couponId) {
        return count("coupon.id", couponId);
    }

    public long countByCouponIdAndUserId(Long couponId, Long userId) {
        return count("coupon.id = ?1 and user.id = ?2", couponId, userId);
    }

    public Optional<CouponUsage> findByOrderId(Long orderId) {
        return find("orderId", orderId).firstResultOptional();
    }

    public long deleteByOrderId(Long orderId) {
        return delete("orderId", orderId);
    }
}
