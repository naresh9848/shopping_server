package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "shipping_methods")
public class ShippingMethod extends BaseEntity {

    @Column(name = "name", nullable = false, length = 80)
    public String name;

    @Column(name = "code", nullable = false, unique = true, length = 40)
    public String code;

    @Column(name = "description", length = 255)
    public String description;

    @Column(name = "base_charge", nullable = false, precision = 10, scale = 2)
    public BigDecimal baseCharge;

    @Column(name = "free_shipping_threshold", precision = 12, scale = 2)
    public BigDecimal freeShippingThreshold;

    @Column(name = "estimated_days_min", nullable = false)
    public int estimatedDaysMin;

    @Column(name = "estimated_days_max", nullable = false)
    public int estimatedDaysMax;

    @Column(name = "active", nullable = false)
    public boolean active = true;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;
}
