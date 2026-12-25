package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** Single source of truth for stock levels of a product. */
@Entity
@Table(name = "inventory")
public class Inventory extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    public Product product;

    @Column(name = "available_stock", nullable = false)
    public int availableStock;

    @Column(name = "reserved_stock", nullable = false)
    public int reservedStock;

    @Column(name = "sold_stock", nullable = false)
    public int soldStock;

    @Column(name = "low_stock_threshold", nullable = false)
    public int lowStockThreshold = 5;

    public boolean isLowStock() {
        return availableStock <= lowStockThreshold;
    }

    public boolean isOutOfStock() {
        return availableStock <= 0;
    }
}
