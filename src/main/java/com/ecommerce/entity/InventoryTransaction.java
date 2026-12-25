package com.ecommerce.entity;

import com.ecommerce.enums.InventoryTransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory_transactions")
public class InventoryTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    public Product product;

    @Column(name = "order_id")
    public Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    public InventoryTransactionType type;

    @Column(name = "quantity", nullable = false)
    public int quantity;

    @Column(name = "available_after", nullable = false)
    public int availableAfter;

    @Column(name = "reserved_after", nullable = false)
    public int reservedAfter;

    @Column(name = "sold_after", nullable = false)
    public int soldAfter;

    @Column(name = "reason", length = 255)
    public String reason;

    @Column(name = "reference", length = 100)
    public String reference;

    @Column(name = "created_by")
    public Long createdBy;
}
