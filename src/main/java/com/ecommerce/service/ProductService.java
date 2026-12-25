package com.ecommerce.service;

import com.ecommerce.dto.admin.AdminDtos.InventoryTransactionResponse;
import com.ecommerce.dto.admin.AdminDtos.StockAdjustmentRequest;
import com.ecommerce.dto.catalog.CatalogDtos.AddProductImageRequest;
import com.ecommerce.dto.catalog.CatalogDtos.AttributeRequest;
import com.ecommerce.dto.catalog.CatalogDtos.BrandFacet;
import com.ecommerce.dto.catalog.CatalogDtos.ProductDetailResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductFacetsResponse;
import com.ecommerce.dto.catalog.CatalogDtos.ProductImageRequest;
import com.ecommerce.dto.catalog.CatalogDtos.ProductRequest;
import com.ecommerce.dto.catalog.CatalogDtos.ProductSummaryResponse;
import com.ecommerce.dto.catalog.CatalogDtos.VariantRequest;
import com.ecommerce.entity.Brand;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Inventory;
import com.ecommerce.entity.InventoryTransaction;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductAttribute;
import com.ecommerce.entity.ProductImage;
import com.ecommerce.entity.ProductVariant;
import com.ecommerce.enums.InventoryTransactionType;
import com.ecommerce.enums.ProductStatus;
import com.ecommerce.enums.VariantType;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.CatalogMapper;
import com.ecommerce.repository.InventoryRepository;
import com.ecommerce.repository.InventoryTransactionRepository;
import com.ecommerce.repository.ProductImageRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductRepository.ProductQuery;
import com.ecommerce.util.Hashing;
import com.ecommerce.util.Money;
import com.ecommerce.util.PageResponse;
import com.ecommerce.util.SlugUtils;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@ApplicationScoped
public class ProductService {

    @Inject
    ProductRepository productRepository;

    @Inject
    ProductImageRepository productImageRepository;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    InventoryTransactionRepository inventoryTransactionRepository;

    @Inject
    CategoryService categoryService;

    @Inject
    BrandService brandService;

    // ---- Storefront queries --------------------------------------------------

    @Transactional
    public PageResponse<ProductSummaryResponse> storefrontSearch(String q, String categorySlug, Long categoryId, List<Long> brandIds,
                                                                 BigDecimal minPrice, BigDecimal maxPrice, BigDecimal minRating,
                                                                 boolean inStockOnly, boolean featuredOnly, boolean discountedOnly,
                                                                 String sort, int page, int size) {
        List<Long> categoryIds = null;
        if (categorySlug != null && !categorySlug.isBlank()) {
            Category category = categoryRepositoryBySlug(categorySlug);
            categoryIds = categoryService.descendantIds(category.id);
        } else if (categoryId != null) {
            categoryIds = categoryService.descendantIds(categoryId);
        }
        ProductQuery query = new ProductQuery(q, categoryIds, brandIds, minPrice, maxPrice, minRating, inStockOnly, featuredOnly,
                discountedOnly, null, false, sort);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var panacheQuery = productRepository.search(query);
        long total = panacheQuery.count();
        List<ProductSummaryResponse> content = panacheQuery.page(Page.of(safePage, safeSize)).list().stream()
                .map(CatalogMapper::toSummary).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    private Category categoryRepositoryBySlug(String slug) {
        return categoryService.getEntityBySlugIfActive(slug)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category not found"));
    }

    @Transactional
    public ProductDetailResponse storefrontDetail(String slug, boolean preview) {
        Product product = productRepository.findBySlug(slug)
                .filter(p -> p.deletedAt == null)
                .orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
        if (!preview) {
            boolean visible = product.status == ProductStatus.ACTIVE
                    && product.category != null && product.category.deletedAt == null && product.category.enabled;
            if (!visible) {
                throw ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found");
            }
        }
        return CatalogMapper.toDetail(product);
    }

    @Transactional
    public List<ProductSummaryResponse> featured(int limit) {
        return productRepository.findFeatured(clampLimit(limit, 8)).stream().map(CatalogMapper::toSummary).toList();
    }

    @Transactional
    public List<ProductSummaryResponse> newArrivals(int limit) {
        return productRepository.findNewArrivals(clampLimit(limit, 8)).stream().map(CatalogMapper::toSummary).toList();
    }

    @Transactional
    public List<ProductSummaryResponse> bestSellers(int limit) {
        return productRepository.findBestSellers(clampLimit(limit, 8)).stream().map(CatalogMapper::toSummary).toList();
    }

    @Transactional
    public List<ProductSummaryResponse> discounted(int limit) {
        return productRepository.findDiscounted(clampLimit(limit, 8)).stream().map(CatalogMapper::toSummary).toList();
    }

    @Transactional
    public List<ProductSummaryResponse> related(Long productId, int limit) {
        Product product = requireNotDeleted(productId);
        return productRepository.findRelated(product.category.id, product.id, clampLimit(limit, 8)).stream()
                .map(CatalogMapper::toSummary).toList();
    }

    @Transactional
    public ProductFacetsResponse facets(String categorySlug) {
        List<Long> categoryIds = null;
        if (categorySlug != null && !categorySlug.isBlank()) {
            categoryIds = categoryService.descendantIds(categoryRepositoryBySlug(categorySlug).id);
        }
        Object[] range = productRepository.priceRangeAndCount(categoryIds);
        List<BrandFacet> brands = productRepository.brandFacets(categoryIds).stream()
                .map(row -> new BrandFacet((Long) row[0], (String) row[1], ((Number) row[2]).longValue()))
                .toList();
        BigDecimal minPrice = range[0] == null ? Money.ZERO : Money.scale((BigDecimal) range[0]);
        BigDecimal maxPrice = range[1] == null ? Money.ZERO : Money.scale((BigDecimal) range[1]);
        long total = range[2] == null ? 0L : ((Number) range[2]).longValue();
        return new ProductFacetsResponse(brands, minPrice, maxPrice, total);
    }

    // ---- Admin queries & mutations -------------------------------------------

    @Transactional
    public PageResponse<ProductSummaryResponse> adminSearch(String q, Long categoryId, Long brandId, ProductStatus status,
                                                            boolean lowStockOnly, int page, int size, String sort) {
        List<Long> categoryIds = categoryId != null ? categoryService.descendantIds(categoryId) : null;
        List<Long> brandIds = brandId != null ? List.of(brandId) : null;
        String effectiveSort = sort == null || sort.isBlank() ? "newest" : sort;
        ProductQuery query = new ProductQuery(q, categoryIds, brandIds, null, null, null, false, false, false,
                status, true, effectiveSort);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var panacheQuery = productRepository.search(query);
        long total = panacheQuery.count();
        List<Product> products = panacheQuery.page(Page.of(safePage, safeSize)).list();
        if (lowStockOnly) {
            products = products.stream()
                    .filter(p -> p.inventory != null && p.inventory.availableStock <= p.inventory.lowStockThreshold)
                    .toList();
        }
        return PageResponse.of(products.stream().map(CatalogMapper::toSummary).toList(), safePage, safeSize, total);
    }

    @Transactional
    public ProductDetailResponse adminDetail(Long id) {
        return CatalogMapper.toDetail(requireNotDeleted(id));
    }

    public Product requireNotDeleted(Long id) {
        return productRepository.findByIdNotDeleted(id)
                .orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
    }

    @Transactional
    public ProductDetailResponse create(ProductRequest request) {
        Product product = new Product();
        Category category = categoryService.require(request.categoryId());
        validatePricing(request.price(), request.discountPrice());
        product.category = category;
        if (request.brandId() != null) {
            product.brand = brandService.require(request.brandId());
        }
        product.name = request.name().trim();
        product.slug = uniqueSlug(product.name, null);
        product.sku = request.sku() != null && !request.sku().isBlank()
                ? uniqueSku(request.sku().trim(), null) : generateSku();
        product.shortDescription = blankToNull(request.shortDescription());
        product.description = request.description();
        product.price = Money.scale(request.price());
        product.discountPrice = request.discountPrice() == null ? null : Money.scale(request.discountPrice());
        product.taxPercentage = request.taxPercentage() == null ? Money.ZERO : Money.scale(request.taxPercentage());
        product.status = request.status() == null ? ProductStatus.DRAFT : request.status();
        product.featured = Boolean.TRUE.equals(request.featured());
        productRepository.persist(product);

        if (request.images() != null) {
            replaceImages(product, request.images());
        }
        if (request.variants() != null) {
            replaceVariants(product, request.variants());
        }
        if (request.attributes() != null) {
            replaceAttributes(product, request.attributes());
        }

        int initialStock = request.initialStock() == null ? 0 : request.initialStock();
        Inventory inventory = new Inventory();
        inventory.product = product;
        inventory.availableStock = initialStock;
        inventory.reservedStock = 0;
        inventory.soldStock = 0;
        inventory.lowStockThreshold = request.lowStockThreshold() == null ? 5 : request.lowStockThreshold();
        inventoryRepository.persist(inventory);
        product.inventory = inventory;
        inventoryTransactionRepository.persist(newTransaction(product, InventoryTransactionType.INITIAL, initialStock,
                "Initial stock", null, null, null));
        productRepository.flush();
        return CatalogMapper.toDetail(product);
    }

    @Transactional
    public ProductDetailResponse update(Long id, ProductRequest request) {
        Product product = requireNotDeleted(id);
        validatePricing(request.price(), request.discountPrice());
        product.category = categoryService.require(request.categoryId());
        product.brand = request.brandId() != null ? brandService.require(request.brandId()) : null;
        product.name = request.name().trim();
        if (request.sku() != null && !request.sku().isBlank()) {
            product.sku = uniqueSku(request.sku().trim(), product.id);
        }
        product.shortDescription = blankToNull(request.shortDescription());
        product.description = request.description();
        product.price = Money.scale(request.price());
        product.discountPrice = request.discountPrice() == null ? null : Money.scale(request.discountPrice());
        product.taxPercentage = request.taxPercentage() == null ? Money.ZERO : Money.scale(request.taxPercentage());
        if (request.status() != null) {
            product.status = request.status();
        }
        if (request.featured() != null) {
            product.featured = request.featured();
        }
        if (request.images() != null) {
            replaceImages(product, request.images());
        }
        if (request.variants() != null) {
            replaceVariants(product, request.variants());
        }
        if (request.attributes() != null) {
            replaceAttributes(product, request.attributes());
        }
        if (request.lowStockThreshold() != null) {
            Inventory inventory = requireInventory(product.id);
            inventory.lowStockThreshold = request.lowStockThreshold();
        }
        productRepository.flush();
        return CatalogMapper.toDetail(product);
    }

    @Transactional
    public void delete(Long id) {
        Product product = requireNotDeleted(id);
        Instant now = Instant.now();
        product.deletedAt = now;
        product.status = ProductStatus.ARCHIVED;
        String suffix = "-deleted-" + product.id;
        product.slug = truncate(product.slug, 240 - suffix.length()) + suffix;
        product.sku = truncate(product.sku, 64 - suffix.length() - 3) + "-D" + product.id;
    }

    @Transactional
    public ProductDetailResponse addImage(Long productId, AddProductImageRequest request) {
        Product product = requireNotDeleted(productId);
        int nextOrder = product.images.stream().mapToInt(i -> i.sortOrder).max().orElse(0) + 1;
        boolean makePrimary = Boolean.TRUE.equals(request.primary()) || product.images.stream().noneMatch(i -> i.primary);
        if (makePrimary) {
            product.images.forEach(i -> i.primary = false);
        }
        ProductImage image = new ProductImage();
        image.product = product;
        image.url = request.url().trim();
        image.altText = blankToNull(request.altText());
        image.color = blankToNull(request.color());
        image.primary = makePrimary;
        image.sortOrder = nextOrder;
        product.images.add(image);
        productImageRepository.persist(image);
        productRepository.flush();
        return CatalogMapper.toDetail(product);
    }

    @Transactional
    public ProductDetailResponse removeImage(Long productId, Long imageId) {
        Product product = requireNotDeleted(productId);
        ProductImage image = productImageRepository.findByIdAndProduct(imageId, productId)
                .orElseThrow(() -> ApiException.notFound("IMAGE_NOT_FOUND", "Image not found"));
        boolean wasPrimary = image.primary;
        product.images.removeIf(i -> i.id.equals(imageId));
        productImageRepository.delete(image);
        productImageRepository.flush();
        if (wasPrimary && !product.images.isEmpty()) {
            product.images.get(0).primary = true;
        }
        productRepository.flush();
        return CatalogMapper.toDetail(product);
    }

    @Transactional
    public InventoryTransactionResponse adjustStock(Long productId, StockAdjustmentRequest request, Long adminId) {
        Product product = requireNotDeleted(productId);
        Inventory inventory = requireInventory(productId);
        if (request.lowStockThreshold() != null) {
            inventory.lowStockThreshold = request.lowStockThreshold();
            inventoryRepository.flush();
        }
        int delta = request.quantityDelta();
        if (delta != 0) {
            int updated = inventoryRepository.adjustAvailable(productId, delta);
            if (updated == 0) {
                throw ApiException.conflict("INSUFFICIENT_STOCK", "Stock cannot be adjusted below zero");
            }
        }
        inventoryRepository.flush();
        Inventory fresh = inventoryRepository.reload(productId);
        InventoryTransaction txn = newTransaction(product, InventoryTransactionType.ADJUSTMENT, delta,
                request.reason(), null, null, adminId);
        txn.availableAfter = fresh.availableStock;
        txn.reservedAfter = fresh.reservedStock;
        txn.soldAfter = fresh.soldStock;
        inventoryTransactionRepository.persist(txn);
        return toTransactionResponse(txn, product.name);
    }

    @Transactional
    public PageResponse<InventoryTransactionResponse> inventoryTransactions(Long productId, int page, int size) {
        Product product = requireNotDeleted(productId);
        var query = inventoryTransactionRepository.findByProduct(productId);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        long total = query.count();
        List<InventoryTransactionResponse> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(t -> toTransactionResponse(t, product.name)).toList();
        return PageResponse.of(content, safePage, safeSize, total);
    }

    public InventoryTransactionResponse toTransactionResponse(InventoryTransaction txn, String productName) {
        return new InventoryTransactionResponse(
                txn.id,
                txn.product != null ? txn.product.id : null,
                productName,
                txn.type.name(),
                txn.quantity,
                txn.availableAfter,
                txn.reservedAfter,
                txn.soldAfter,
                txn.reason,
                txn.reference,
                txn.orderId,
                txn.createdAt);
    }

    public InventoryTransaction newTransaction(Product product, InventoryTransactionType type, int quantity, String reason,
                                               String reference, Long orderId, Long createdBy) {
        Inventory inventory = product.inventory != null ? product.inventory : requireInventory(product.id);
        InventoryTransaction txn = new InventoryTransaction();
        txn.product = product;
        txn.type = type;
        txn.quantity = quantity;
        txn.availableAfter = inventory.availableStock;
        txn.reservedAfter = inventory.reservedStock;
        txn.soldAfter = inventory.soldStock;
        txn.reason = reason;
        txn.reference = reference;
        txn.orderId = orderId;
        txn.createdBy = createdBy;
        return txn;
    }

    public Inventory requireInventory(Long productId) {
        return inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> ApiException.conflict("INVENTORY_MISSING", "Inventory record is missing for this product"));
    }

    // ---- Helpers --------------------------------------------------------------

    private void validatePricing(BigDecimal price, BigDecimal discountPrice) {
        if (price == null || price.signum() <= 0) {
            throw ApiException.badRequest("INVALID_PRICE", "Price must be greater than zero");
        }
        if (discountPrice != null && discountPrice.compareTo(price) > 0) {
            throw ApiException.badRequest("INVALID_DISCOUNT_PRICE", "Discount price cannot be greater than the MRP");
        }
    }

    private void replaceImages(Product product, List<ProductImageRequest> requests) {
        if (requests.size() > 10) {
            throw ApiException.badRequest("TOO_MANY_IMAGES", "A product can have at most 10 images");
        }
        if (!product.images.isEmpty()) {
            product.images.clear();
            // Flush the orphan removals before inserting replacements so unique indexes are never violated.
            productRepository.flush();
        }
        int order = 0;
        boolean primaryAssigned = false;
        for (ProductImageRequest r : requests) {
            ProductImage image = new ProductImage();
            image.product = product;
            image.url = r.url().trim();
            image.altText = blankToNull(r.altText());
            image.color = blankToNull(r.color());
            image.sortOrder = order++;
            boolean isPrimary = Boolean.TRUE.equals(r.primary()) && !primaryAssigned;
            if (isPrimary) {
                primaryAssigned = true;
            }
            image.primary = isPrimary;
            product.images.add(image);
        }
        if (!primaryAssigned && !product.images.isEmpty()) {
            product.images.get(0).primary = true;
        }
    }

    private void replaceVariants(Product product, List<VariantRequest> requests) {
        if (!product.variants.isEmpty()) {
            product.variants.clear();
            // Flush deletes first; ux_product_variants is unique on (product_id, variant_type, value).
            productRepository.flush();
        }
        int order = 0;
        Set<String> seen = new HashSet<>();
        for (VariantRequest r : requests) {
            String value = r.value().trim();
            String key = r.type().name() + "|" + value.toLowerCase(Locale.ROOT);
            if (!seen.add(key)) {
                continue;
            }
            ProductVariant variant = new ProductVariant();
            variant.product = product;
            variant.variantType = r.type();
            variant.value = value;
            variant.hexCode = blankToNull(r.hexCode());
            variant.priceAdjustment = r.priceAdjustment() == null ? Money.ZERO : Money.scale(r.priceAdjustment());
            variant.sortOrder = order++;
            product.variants.add(variant);
        }
    }

    private void replaceAttributes(Product product, List<AttributeRequest> requests) {
        if (!product.attributes.isEmpty()) {
            product.attributes.clear();
            productRepository.flush();
        }
        int order = 0;
        for (AttributeRequest r : requests) {
            ProductAttribute attribute = new ProductAttribute();
            attribute.product = product;
            attribute.attributeName = r.name().trim();
            attribute.attributeValue = r.value().trim();
            attribute.sortOrder = order++;
            product.attributes.add(attribute);
        }
    }

    private String uniqueSlug(String name, Long excludeId) {
        String base = SlugUtils.slugify(name);
        if (base.length() > 190) {
            base = base.substring(0, 190);
        }
        String candidate = base;
        int suffix = 2;
        while (productRepository.existsBySlug(candidate, excludeId)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    private String uniqueSku(String sku, Long excludeId) {
        if (excludeId != null) {
            Product existing = productRepository.findByIdNotDeleted(excludeId).orElse(null);
            if (existing != null && existing.sku.equalsIgnoreCase(sku)) {
                return existing.sku;
            }
        }
        String base = sku.toUpperCase(Locale.ROOT);
        String candidate = base;
        int suffix = 2;
        while (productRepository.existsBySku(candidate, excludeId)) {
            candidate = (base.length() > 50 ? base.substring(0, 50) : base) + "-" + suffix++;
        }
        return candidate;
    }

    private String generateSku() {
        for (int i = 0; i < 10; i++) {
            String candidate = "SKU-" + Hashing.secureToken(6).replace("-", "X").replace("_", "Y").toUpperCase(Locale.ROOT);
            candidate = candidate.substring(0, Math.min(14, candidate.length()));
            if (!productRepository.existsBySku(candidate, null)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique SKU");
    }

    private static int clampLimit(int limit, int fallback) {
        if (limit <= 0) {
            return fallback;
        }
        return Math.min(limit, 24);
    }

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
