package com.ecommerce.entity;

import com.ecommerce.enums.ReviewStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "product_reviews")
public class ProductReview extends SoftDeleteEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    public Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Column(name = "order_id")
    public Long orderId;

    @Column(name = "rating", nullable = false)
    public int rating;

    @Column(name = "title", length = 150)
    public String title;

    @Column(name = "comment", columnDefinition = "text")
    public String comment;

    @Column(name = "verified_purchase", nullable = false)
    public boolean verifiedPurchase;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    public ReviewStatus status = ReviewStatus.PUBLISHED;

    @Column(name = "helpful_count", nullable = false)
    public int helpfulCount;

    @OneToMany(mappedBy = "review", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    public List<ReviewImage> images = new ArrayList<>();
}
