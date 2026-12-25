package com.ecommerce.service;

import com.ecommerce.dto.catalog.CatalogDtos.BrandRequest;
import com.ecommerce.dto.catalog.CatalogDtos.BrandResponse;
import com.ecommerce.entity.Brand;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.CatalogMapper;
import com.ecommerce.repository.BrandRepository;
import com.ecommerce.util.SlugUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class BrandService {

    @Inject
    BrandRepository brandRepository;

    @Transactional
    public List<BrandResponse> list(boolean includeDisabled) {
        List<Brand> brands = includeDisabled ? brandRepository.findAllNotDeleted() : brandRepository.findActive();
        return brands.stream()
                .sorted((a, b) -> a.name.compareToIgnoreCase(b.name))
                .map(b -> CatalogMapper.toBrandResponse(b, brandRepository.countProducts(b.id)))
                .toList();
    }

    public Brand require(Long id) {
        return brandRepository.findByIdNotDeleted(id)
                .orElseThrow(() -> ApiException.notFound("BRAND_NOT_FOUND", "Brand not found"));
    }

    @Transactional
    public BrandResponse create(BrandRequest request) {
        Brand brand = new Brand();
        apply(brand, request);
        brand.slug = uniqueSlug(request.slug(), request.name(), null);
        brandRepository.persist(brand);
        return CatalogMapper.toBrandResponse(brand, 0);
    }

    @Transactional
    public BrandResponse update(Long id, BrandRequest request) {
        Brand brand = require(id);
        apply(brand, request);
        brand.slug = uniqueSlug(request.slug(), request.name(), id);
        return CatalogMapper.toBrandResponse(brand, brandRepository.countProducts(id));
    }

    @Transactional
    public void delete(Long id) {
        Brand brand = require(id);
        long products = brandRepository.countProducts(id);
        if (products > 0) {
            throw ApiException.conflict("BRAND_HAS_PRODUCTS", "This brand still has " + products + " product(s). Reassign them first.");
        }
        brand.deletedAt = Instant.now();
        brand.enabled = false;
        brand.slug = (brand.slug.length() > 95 ? brand.slug.substring(0, 95) : brand.slug) + "-deleted-" + brand.id;
    }

    private void apply(Brand brand, BrandRequest request) {
        brand.name = request.name().trim();
        brand.description = request.description();
        brand.logoUrl = request.logoUrl() == null || request.logoUrl().isBlank() ? null : request.logoUrl().trim();
        brand.enabled = request.enabled() == null || request.enabled();
    }

    private String uniqueSlug(String requestedSlug, String name, Long excludeId) {
        String base = requestedSlug != null && !requestedSlug.isBlank() ? SlugUtils.slugify(requestedSlug) : SlugUtils.slugify(name);
        if (base.length() > 110) {
            base = base.substring(0, 110);
        }
        String candidate = base;
        int suffix = 2;
        while (brandRepository.existsBySlug(candidate, excludeId)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }
}
