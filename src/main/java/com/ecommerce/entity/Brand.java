package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "brands")
public class Brand extends SoftDeleteEntity {

    @Column(name = "name", nullable = false, length = 100)
    public String name;

    @Column(name = "slug", nullable = false, unique = true, length = 120)
    public String slug;

    @Column(name = "description", length = 1000)
    public String description;

    @Column(name = "logo_url", length = 1000)
    public String logoUrl;

    @Column(name = "enabled", nullable = false)
    public boolean enabled = true;
}
