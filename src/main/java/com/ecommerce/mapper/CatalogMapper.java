package com.ecommerce.mapper;

import com.ecommerce.dto.catalog.CatalogDtos.BrandResponse;
import com.ecommerce.dto.catalog.CatalogDtos.CategoryResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductAttributeResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductDetailResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductImageResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductSummaryResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductVariantResponse;
import com.ecommerce.entity.Brand;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductAttribute;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.ProductVariant;
import com.ecommerce.enums.VariantType;
import com.ecommerce.service.PricingService;
import com.ecommerce.util.Money;

import java.math.RoundingMode;
import java.util.List;

public final class CatalogMapper {

    private CatalogMapper() {
    }

    public static CategoryResponse toCategoryResponse(Category category, String parentName, long productCount,
                                                      List<CategoryResponse> children) {
        return new CategoryResponse(
                category.id,
                category.name,
                category.slug,
                category.description,
                category.parent != null ? category.parent.id : null,
                parentName,
                category.imageUrl,
                category.enabled,
                category.sortOrder,
                productCount,
                children == null ? List.of() : children,
                category.createdAt,
                category.updatedAt);
    }

    public static BrandResponse toBrandResponse(Brand brand, long productCount) {
        return new BrandResponse(
                brand.id,
                brand.name,
                brand.slug,
                brand.description,
                brand.logoUrl,
                brand.enabled,
                productCount,
                brand.createdAt);
    }

    public static ProductSummaryResponse toSummary(Product product) {
        Inventory inventory = product.inventory;
        int available = inventory == null ? 0 : inventory.availableStock;
        String image = PricingService.primaryImage(product);
        String categoryName = product.category != null ? product.category.name : null;
        String categorySlug = product.category != null ? product.category.slug : null;
        String brandName = product.brand != null ? product.brand.name : null;
        Long brandId = product.brand != null ? product.brand.id : null;
        return new ProductSummaryResponse(
                product.id,
                product.name,
                product.slug,
                product.sku,
                product.shortDescription,
                brandId,
                brandName,
                product.category != null ? product.category.id : null,
                categoryName,
                categorySlug,
                Money.scale(product.price),
                product.discountPrice != null ? Money.scale(product.discountPrice) : null,
                Money.scale(product.sellingPrice()),
                product.discountPercent(),
                Money.scale(product.taxPercentage),
                product.ratingAverage == null ? java.math.BigDecimal.ZERO : product.ratingAverage.setScale(2, RoundingMode.HALF_UP),
                product.ratingCount,
                available,
                available > 0 && product.status == com.ecommerce.enums.ProductStatus.ACTIVE,
                image,
                product.featured,
                product.status.name(),
                product.createdAt);
    }

    public static ProductDetailResponse toDetail(Product product) {
        Inventory inventory = product.inventory;
        int available = inventory == null ? 0 : inventory.availableStock;
        int reserved = inventory == null ? 0 : inventory.reservedStock;
        int sold = inventory == null ? 0 : inventory.soldStock;
        int threshold = inventory == null ? 5 : inventory.lowStockThreshold;
        String stockStatus = available <= 0 ? "OUT_OF_STOCK" : (available <= threshold ? "LOW_STOCK" : "IN_STOCK");

        List<ProductImageResponse> images = product.images.stream()
                .map(CatalogMapper::toImageResponse).toList();
        List<ProductVariantResponse> variants = product.variants.stream()
                .map(CatalogMapper::toVariantResponse).toList();
        List<ProductVariantResponse> sizes = variants.stream().filter(v -> "SIZE".equals(v.type())).toList();
        List<ProductVariantResponse> colors = variants.stream().filter(v -> "COLOR".equals(v.type())).toList();
        List<ProductAttributeResponse> attributes = product.attributes.stream()
                .map(CatalogMapper::toAttributeResponse).toList();

        return new ProductDetailResponse(
                product.id,
                product.name,
                product.slug,
                product.sku,
                product.shortDescription,
                product.description,
                product.category != null ? product.category.id : null,
                product.category != null ? product.category.name : null,
                product.category != null ? product.category.slug : null,
                product.brand != null ? product.brand.id : null,
                product.brand != null ? product.brand.name : null,
                product.brand != null ? product.brand.slug : null,
                Money.scale(product.price),
                product.discountPrice != null ? Money.scale(product.discountPrice) : null,
                Money.scale(product.sellingPrice()),
                product.discountPercent(),
                Money.scale(product.taxPercentage),
                product.status.name(),
                product.featured,
                product.ratingAverage == null ? java.math.BigDecimal.ZERO : product.ratingAverage.setScale(2, RoundingMode.HALF_UP),
                product.ratingCount,
                available,
                reserved,
                sold,
                threshold,
                stockStatus,
                images,
                sizes,
                colors,
                attributes,
                product.createdAt,
                product.updatedAt);
    }

    public static ProductImageResponse toImageResponse(ProductImage image) {
        return new ProductImageResponse(image.id, image.url, image.altText, image.color, image.sortOrder, image.primary);
    }

    public static ProductVariantResponse toVariantResponse(ProductVariant variant) {
        return new ProductVariantResponse(variant.id, variant.variantType.name(), variant.value, variant.hexCode,
                Money.nullToZero(variant.priceAdjustment), variant.sortOrder);
    }

    public static ProductAttributeResponse toAttributeResponse(ProductAttribute attribute) {
        return new ProductAttributeResponse(attribute.id, attribute.attributeName, attribute.attributeValue, attribute.sortOrder);
    }

    public static List<ProductVariantResponse> filterVariants(List<ProductVariantResponse> variants, VariantType type) {
        return variants.stream().filter(v -> v.type().equals(type.name())).toList();
    }
}
