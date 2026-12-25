package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories")
public class Category extends SoftDeleteEntity {

    @Column(name = "name", nullable = false, length = 100)
    public String name;

    @Column(name = "slug", nullable = false, unique = true, length = 120)
    public String slug;

    @Column(name = "description", length = 1000)
    public String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    public Category parent;

    @Column(name = "image_url", length = 1000)
    public String imageUrl;

    @Column(name = "enabled", nullable = false)
    public boolean enabled = true;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;
}
