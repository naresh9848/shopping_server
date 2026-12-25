package com.ecommerce.service;

import com.ecommerce.dto.catalog.CatalogDtos.CategoryRequest;
import com.ecommerce.dto.catalog.CatalogDtos.CategoryResponse;
import com.ecommerce.entity.Category;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.CatalogMapper;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.util.SlugUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class CategoryService {

    @Inject
    CategoryRepository categoryRepository;

    @Inject
    ProductRepository productRepository;

    @Transactional
    public List<CategoryResponse> tree(boolean includeDisabled) {
        List<Category> all = includeDisabled ? categoryRepository.findAllNotDeleted() : categoryRepository.findActive();
        Map<Long, Long> counts = productRepository.countByCategory();
        all.sort(Comparator.comparingInt((Category c) -> c.sortOrder).thenComparing(c -> c.name));
        Map<Long, List<Category>> byParent = new HashMap<>();
        List<Category> roots = new ArrayList<>();
        Map<Long, Category> byId = new HashMap<>();
        for (Category c : all) {
            byId.put(c.id, c);
        }
        for (Category c : all) {
            if (c.parent == null || !byId.containsKey(c.parent.id)) {
                roots.add(c);
            } else {
                byParent.computeIfAbsent(c.parent.id, k -> new ArrayList<>()).add(c);
            }
        }
        List<CategoryResponse> result = new ArrayList<>();
        for (Category root : roots) {
            result.add(toTree(root, byParent, counts, byId));
        }
        return result;
    }

    private CategoryResponse toTree(Category category, Map<Long, List<Category>> byParent, Map<Long, Long> counts, Map<Long, Category> byId) {
        List<CategoryResponse> children = new ArrayList<>();
        long direct = counts.getOrDefault(category.id, 0L);
        long subtree = direct;
        for (Category child : byParent.getOrDefault(category.id, List.of())) {
            CategoryResponse childResponse = toTree(child, byParent, counts, byId);
            children.add(childResponse);
            subtree += childResponse.productCount();
        }
        String parentName = category.parent != null && byId.containsKey(category.parent.id) ? byId.get(category.parent.id).name : null;
        return CatalogMapper.toCategoryResponse(category, parentName, subtree, children);
    }

    @Transactional
    public Optional<Category> getEntityBySlugIfActive(String slug) {
        return categoryRepository.findBySlug(slug).filter(c -> c.deletedAt == null && c.enabled);
    }

    @Transactional
    public CategoryResponse getBySlug(String slug) {
        Category category = getEntityBySlugIfActive(slug)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category not found"));
        return buildSingle(category);
    }

    @Transactional
    public CategoryResponse getById(Long id) {
        Category category = require(id);
        return buildSingle(category);
    }

    private CategoryResponse buildSingle(Category category) {
        Map<Long, Long> counts = productRepository.countByCategory();
        List<Category> all = categoryRepository.findAllNotDeleted();
        List<CategoryResponse> children = all.stream()
                .filter(c -> c.parent != null && c.parent.id.equals(category.id))
                .sorted(Comparator.comparingInt((Category c) -> c.sortOrder).thenComparing(c -> c.name))
                .map(c -> CatalogMapper.toCategoryResponse(c, category.name, counts.getOrDefault(c.id, 0L), List.of()))
                .toList();
        String parentName = category.parent != null ? category.parent.name : null;
        return CatalogMapper.toCategoryResponse(category, parentName, counts.getOrDefault(category.id, 0L), children);
    }

    private List<CategoryResponse> flatten(List<CategoryResponse> nodes) {
        List<CategoryResponse> result = new ArrayList<>();
        for (CategoryResponse node : nodes) {
            result.add(node);
            result.addAll(flatten(node.children()));
        }
        return result;
    }

    @Transactional
    public Category require(Long id) {
        return categoryRepository.findByIdNotDeleted(id)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category not found"));
    }

    /** Returns the ids of the category and all of its descendants (for product filtering). */
    public List<Long> descendantIds(Long rootId) {
        List<Category> all = categoryRepository.findAllNotDeleted();
        Map<Long, List<Long>> childrenByParent = new HashMap<>();
        for (Category c : all) {
            if (c.parent != null) {
                childrenByParent.computeIfAbsent(c.parent.id, k -> new ArrayList<>()).add(c.id);
            }
        }
        Set<Long> ids = new LinkedHashSet<>();
        collect(rootId, childrenByParent, ids);
        return new ArrayList<>(ids);
    }

    private void collect(Long id, Map<Long, List<Long>> childrenByParent, Set<Long> acc) {
        if (!acc.add(id)) {
            return;
        }
        for (Long child : childrenByParent.getOrDefault(id, List.of())) {
            collect(child, childrenByParent, acc);
        }
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        Category category = new Category();
        apply(category, request);
        category.slug = uniqueSlug(request.slug(), request.name(), null);
        categoryRepository.persist(category);
        return buildSingle(category);
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = require(id);
        if (request.parentId() != null && request.parentId().equals(id)) {
            throw ApiException.badRequest("INVALID_PARENT", "A category cannot be its own parent");
        }
        if (request.parentId() != null && descendantIds(id).contains(request.parentId())) {
            throw ApiException.badRequest("INVALID_PARENT", "A category cannot be moved under its own subcategory");
        }
        apply(category, request);
        category.slug = uniqueSlug(request.slug(), request.name(), id);
        return buildSingle(category);
    }

    @Transactional
    public void delete(Long id) {
        Category category = require(id);
        if (categoryRepository.hasChildren(id)) {
            throw ApiException.conflict("CATEGORY_HAS_CHILDREN", "Move or delete the subcategories first");
        }
        long products = productRepository.countByCategory().getOrDefault(id, 0L);
        if (products > 0) {
            throw ApiException.conflict("CATEGORY_HAS_PRODUCTS", "This category still has " + products + " product(s). Reassign them first.");
        }
        category.deletedAt = Instant.now();
        category.enabled = false;
        category.slug = truncate(category.slug, 100) + "-deleted-" + category.id;
    }

    private void apply(Category category, CategoryRequest request) {
        category.name = request.name().trim();
        category.description = request.description();
        category.imageUrl = blankToNull(request.imageUrl());
        category.enabled = request.enabled() == null || request.enabled();
        category.sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        if (request.parentId() != null) {
            Category parent = require(request.parentId());
            category.parent = parent;
        } else {
            category.parent = null;
        }
    }

    private String uniqueSlug(String requestedSlug, String name, Long excludeId) {
        String base = requestedSlug != null && !requestedSlug.isBlank() ? SlugUtils.slugify(requestedSlug) : SlugUtils.slugify(name);
        String candidate = base.length() > 110 ? base.substring(0, 110) : base;
        int suffix = 2;
        while (categoryRepository.existsBySlug(candidate, excludeId)) {
            candidate = truncate(base, 105) + "-" + suffix++;
        }
        return candidate;
    }

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
