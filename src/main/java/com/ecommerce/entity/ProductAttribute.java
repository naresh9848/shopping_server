package com.ecommerce.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "product_attributes")
public class ProductAttribute extends BaseEntity {

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    public Product product;

    @Column(name = "attribute_name", nullable = false, length = 100)
    public String attributeName;

    @Column(name = "attribute_value", nullable = false, length = 255)
    public String attributeValue;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;
}
