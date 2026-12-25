package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "product_images")
public class ProductImage extends BaseEntity {

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    public Product product;

    @Column(name = "url", nullable = false, length = 1000)
    public String url;

    @Column(name = "alt_text", length = 200)
    public String altText;

    /** Optional colour option (product variant value) this image belongs to; null = general image. */
    @Column(name = "color", length = 60)
    public String color;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;

    @Column(name = "is_primary", nullable = false)
    public boolean primary;
}
