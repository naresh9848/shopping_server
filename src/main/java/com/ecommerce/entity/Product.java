package com.ecommerce.entity;

import com.ecommerce.enums.ProductStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "products")
public class Product extends SoftDeleteEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    public Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "brand_id")
    public Brand brand;

    @Column(name = "name", nullable = false, length = 200)
    public String name;

    @Column(name = "slug", nullable = false, unique = true, length = 240)
    public String slug;

    @Column(name = "sku", nullable = false, unique = true, length = 64)
    public String sku;

    @Column(name = "short_description", length = 500)
    public String shortDescription;

    @Column(name = "description", columnDefinition = "text")
    public String description;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    public BigDecimal price;

    @Column(name = "discount_price", precision = 12, scale = 2)
    public BigDecimal discountPrice;

    @Column(name = "tax_percentage", nullable = false, precision = 5, scale = 2)
    public BigDecimal taxPercentage = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    public ProductStatus status = ProductStatus.DRAFT;

    @Column(name = "is_featured", nullable = false)
    public boolean featured;

    @Column(name = "rating_average", nullable = false, precision = 3, scale = 2)
    public BigDecimal ratingAverage = BigDecimal.ZERO;

    @Column(name = "rating_count", nullable = false)
    public int ratingCount;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC, id ASC")
    @BatchSize(size = 25)
    public List<ProductImage> images = new ArrayList<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC, id ASC")
    @BatchSize(size = 25)
    public List<ProductVariant> variants = new ArrayList<>();

    @OneToOne(mappedBy = "product", fetch = FetchType.LAZY)
    public Inventory inventory;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC, id ASC")
    @BatchSize(size = 25)
    public List<ProductAttribute> attributes = new ArrayList<>();

    /** Effective selling price: discounted price when present, otherwise MRP. */
    public BigDecimal sellingPrice() {
        return discountPrice != null ? discountPrice : price;
    }

    public int discountPercent() {
        if (discountPrice == null || price == null || price.signum() <= 0) {
            return 0;
        }
        return price.subtract(discountPrice)
                .multiply(BigDecimal.valueOf(100))
                .divide(price, 0, java.math.RoundingMode.HALF_UP)
                .intValue();
    }
}
