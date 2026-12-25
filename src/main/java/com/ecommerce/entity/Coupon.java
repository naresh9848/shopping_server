package com.ecommerce.entity;

import com.ecommerce.enums.DiscountType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "coupons")
public class Coupon extends SoftDeleteEntity {

    @Column(name = "code", nullable = false, unique = true, length = 40)
    public String code;

    @Column(name = "description", length = 500)
    public String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", nullable = false, length = 20)
    public DiscountType discountType;

    @Column(name = "discount_value", nullable = false, precision = 12, scale = 2)
    public BigDecimal discountValue;

    @Column(name = "min_order_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal minOrderAmount = BigDecimal.ZERO;

    @Column(name = "max_discount_amount", precision = 12, scale = 2)
    public BigDecimal maxDiscountAmount;

    @Column(name = "start_date", nullable = false)
    public Instant startDate;

    @Column(name = "end_date", nullable = false)
    public Instant endDate;

    @Column(name = "usage_limit")
    public Integer usageLimit;

    @Column(name = "per_customer_limit", nullable = false)
    public int perCustomerLimit = 1;

    @Column(name = "first_order_only", nullable = false)
    public boolean firstOrderOnly;

    @Column(name = "active", nullable = false)
    public boolean active = true;

    @Column(name = "created_by")
    public Long createdBy;

    /** Empty set = coupon applies to all products. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "coupon_products", joinColumns = @JoinColumn(name = "coupon_id"))
    @Column(name = "product_id")
    public Set<Long> productIds = new HashSet<>();

    /** Empty set = coupon applies to all categories. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "coupon_categories", joinColumns = @JoinColumn(name = "coupon_id"))
    @Column(name = "category_id")
    public Set<Long> categoryIds = new HashSet<>();
}
