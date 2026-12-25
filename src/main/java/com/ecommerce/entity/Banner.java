package com.ecommerce.entity;

import com.ecommerce.enums.BannerPosition;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "banners")
public class Banner extends SoftDeleteEntity {

    @Column(name = "title", nullable = false, length = 150)
    public String title;

    @Column(name = "subtitle", length = 500)
    public String subtitle;

    @Column(name = "image_url", length = 1000)
    public String imageUrl;

    @Column(name = "link_url", length = 500)
    public String linkUrl;

    @Column(name = "cta_label", length = 60)
    public String ctaLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "position", nullable = false, length = 20)
    public BannerPosition position = BannerPosition.HERO;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;

    @Column(name = "active", nullable = false)
    public boolean active = true;

    @Column(name = "start_date")
    public Instant startDate;

    @Column(name = "end_date")
    public Instant endDate;
}
