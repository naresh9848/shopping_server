package com.ecommerce.dto.catalog;

import com.ecommerce.enums.ProductStatus;
import com.ecommerce.enums.VariantType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    // ---- Categories ---------------------------------------------------------

    public record CategoryRequest(
            @NotBlank(message = "Category name is required")
            @Size(max = 100, message = "Category name must be at most 100 characters")
            String name,

            @Size(max = 120, message = "Slug must be at most 120 characters")
            @Pattern(regexp = "^$|^[a-z0-9]+(?:-[a-z0-9]+)*$", message = "Slug may contain lowercase letters, digits and hyphens only")
            String slug,

            @Size(max = 1000, message = "Description must be at most 1000 characters")
            String description,

            Long parentId,

            @Size(max = 1000, message = "Image URL is too long")
            String imageUrl,

            Boolean enabled,

            Integer sortOrder) {
    }

    public record CategoryResponse(
            Long id,
            String name,
            String slug,
            String description,
            Long parentId,
            String parentName,
            String imageUrl,
            boolean enabled,
            int sortOrder,
            long productCount,
            List<CategoryResponse> children,
            Instant createdAt,
            Instant updatedAt) {
    }

    // ---- Brands -------------------------------------------------------------

    public record BrandRequest(
            @NotBlank(message = "Brand name is required")
            @Size(max = 100, message = "Brand name must be at most 100 characters")
            String name,

            @Size(max = 120, message = "Slug must be at most 120 characters")
            @Pattern(regexp = "^$|^[a-z0-9]+(?:-[a-z0-9]+)*$", message = "Slug may contain lowercase letters, digits and hyphens only")
            String slug,

            @Size(max = 1000, message = "Description must be at most 1000 characters")
            String description,

            @Size(max = 1000, message = "Logo URL is too long")
            String logoUrl,

            Boolean enabled) {
    }

    public record BrandResponse(
            Long id,
            String name,
            String slug,
            String description,
            String logoUrl,
            boolean enabled,
            long productCount,
            Instant createdAt) {
    }

    // ---- Products -----------------------------------------------------------

    public record ProductImageResponse(
            Long id,
            String url,
            String altText,
            String color,
            int sortOrder,
            boolean primary) {
    }

    public record ProductVariantResponse(
            Long id,
            String type,
            String value,
            String hexCode,
            BigDecimal priceAdjustment,
            int sortOrder) {
    }

    public record ProductAttributeResponse(
            Long id,
            String name,
            String value,
            int sortOrder) {
    }

    public record ProductImageRequest(
            @NotBlank(message = "Image URL is required")
            @Size(max = 1000, message = "Image URL is too long")
            String url,

            @Size(max = 200, message = "Alt text must be at most 200 characters")
            String altText,

            @Size(max = 60, message = "Colour must be at most 60 characters")
            String color,

            Boolean primary) {
    }

    public record VariantRequest(
            @NotNull(message = "Variant type is required")
            VariantType type,

            @NotBlank(message = "Variant value is required")
            @Size(max = 60, message = "Variant value must be at most 60 characters")
            String value,

            @Pattern(regexp = "^$|^#[0-9A-Fa-f]{6}$", message = "Hex code must look like #RRGGBB")
            String hexCode,

            @DecimalMin(value = "0.0", message = "Price adjustment cannot be negative")
            BigDecimal priceAdjustment) {
    }

    public record AttributeRequest(
            @NotBlank(message = "Attribute name is required")
            @Size(max = 100, message = "Attribute name must be at most 100 characters")
            String name,

            @NotBlank(message = "Attribute value is required")
            @Size(max = 255, message = "Attribute value must be at most 255 characters")
            String value) {
    }

    public record ProductRequest(
            @NotBlank(message = "Product name is required")
            @Size(max = 200, message = "Product name must be at most 200 characters")
            String name,

            @Size(max = 64, message = "SKU must be at most 64 characters")
            String sku,

            @Size(max = 500, message = "Short description must be at most 500 characters")
            String shortDescription,

            String description,

            @NotNull(message = "Category is required")
            Long categoryId,

            Long brandId,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            BigDecimal price,

            @DecimalMin(value = "0.0", message = "Discount price cannot be negative")
            BigDecimal discountPrice,

            @DecimalMin(value = "0.0", message = "Tax percentage cannot be negative")
            @DecimalMax(value = "100.0", message = "Tax percentage cannot exceed 100")
            BigDecimal taxPercentage,

            ProductStatus status,

            Boolean featured,

            @Min(value = 0, message = "Low-stock threshold cannot be negative")
            Integer lowStockThreshold,

            @Min(value = 0, message = "Initial stock cannot be negative")
            Integer initialStock,

            @Size(max = 10, message = "A product can have at most 10 images")
            List<@Valid ProductImageRequest> images,

            @Size(max = 30, message = "A product can have at most 30 variants")
            List<@Valid VariantRequest> variants,

            @Size(max = 30, message = "A product can have at most 30 attributes")
            List<@Valid AttributeRequest> attributes) {
    }

    public record ProductSummaryResponse(
            Long id,
            String name,
            String slug,
            String sku,
            String shortDescription,
            Long brandId,
            String brandName,
            Long categoryId,
            String categoryName,
            String categorySlug,
            BigDecimal price,
            BigDecimal discountPrice,
            BigDecimal sellingPrice,
            int discountPercent,
            BigDecimal taxPercentage,
            BigDecimal ratingAverage,
            int ratingCount,
            int availableStock,
            boolean inStock,
            String primaryImageUrl,
            boolean featured,
            String status,
            Instant createdAt) {
    }

    public record ProductDetailResponse(
            Long id,
            String name,
            String slug,
            String sku,
            String shortDescription,
            String description,
            Long categoryId,
            String categoryName,
            String categorySlug,
            Long brandId,
            String brandName,
            String brandSlug,
            BigDecimal price,
            BigDecimal discountPrice,
            BigDecimal sellingPrice,
            int discountPercent,
            BigDecimal taxPercentage,
            String status,
            boolean featured,
            BigDecimal ratingAverage,
            int ratingCount,
            int availableStock,
            int reservedStock,
            int soldStock,
            int lowStockThreshold,
            String stockStatus,
            List<ProductImageResponse> images,
            List<ProductVariantResponse> sizes,
            List<ProductVariantResponse> colors,
            List<ProductAttributeResponse> attributes,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record BrandFacet(Long id, String name, long productCount) {
    }

    public record ProductFacetsResponse(
            List<BrandFacet> brands,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            long totalProducts) {
    }

    public record AddProductImageRequest(
            @NotBlank(message = "Image URL is required")
            @Size(max = 1000, message = "Image URL is too long")
            String url,

            @Size(max = 200, message = "Alt text must be at most 200 characters")
            String altText,

            @Size(max = 60, message = "Colour must be at most 60 characters")
            String color,

            Boolean primary) {
    }
}
