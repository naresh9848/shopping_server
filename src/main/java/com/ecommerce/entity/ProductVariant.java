package com.ecommerce.entity;

import com.ecommerce.enums.VariantType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * A selectable product option (SIZE or COLOR). Stock is tracked at product level
 * (see {@link Inventory}); the price adjustment is applied when the option is selected.
 */
@Entity
@Table(name = "product_variants")
public class ProductVariant extends BaseEntity {

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    public Product product;

    @Enumerated(EnumType.STRING)
    @Column(name = "variant_type", nullable = false, length = 10)
    public VariantType variantType;

    @Column(name = "value", nullable = false, length = 60)
    public String value;

    @Column(name = "hex_code", length = 7)
    public String hexCode;

    @Column(name = "price_adjustment", nullable = false, precision = 12, scale = 2)
    public BigDecimal priceAdjustment = BigDecimal.ZERO;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;
}
