package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A successful add-to-cart action, for signed-in customers or guests. */
@Entity
@Table(name = "cart_events")
public class CartEvent extends BaseEntity {

    @Column(name = "user_id")
    public Long userId;

    @Column(name = "visitor_id", length = 64)
    public String visitorId;

    @Column(name = "product_id")
    public Long productId;

    @Column(name = "product_name", nullable = false, length = 200)
    public String productName;

    @Column(name = "quantity", nullable = false)
    public int quantity;
}
