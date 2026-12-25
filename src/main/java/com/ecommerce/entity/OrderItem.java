package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Immutable snapshot of a purchased product at the time the order was placed. */
@Entity
@Table(name = "order_items")
public class OrderItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    public Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    public Product product;

    @Column(name = "product_name", nullable = false, length = 200)
    public String productName;

    @Column(name = "sku", nullable = false, length = 64)
    public String sku;

    @Column(name = "image_url", length = 1000)
    public String imageUrl;

    @Column(name = "size", length = 60)
    public String size;

    @Column(name = "color", length = 60)
    public String color;

    @Column(name = "mrp", nullable = false, precision = 12, scale = 2)
    public BigDecimal mrp;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    public BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    public int quantity;

    @Column(name = "tax_percentage", nullable = false, precision = 5, scale = 2)
    public BigDecimal taxPercentage = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "coupon_discount", nullable = false, precision = 12, scale = 2)
    public BigDecimal couponDiscount = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    public BigDecimal lineTotal = BigDecimal.ZERO;
}
