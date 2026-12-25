package com.ecommerce.repository;

import com.ecommerce.entity.Product;
import com.ecommerce.enums.ProductStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ProductRepository implements PanacheRepository<Product> {

    /**
     * Database-side search/filter criteria. A {@code null} status with {@code anyStatus=false}
     * means "storefront visible" (ACTIVE products in enabled, non-deleted categories).
     */
    public record ProductQuery(
            String q,
            List<Long> categoryIds,
            List<Long> brandIds,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            BigDecimal minRating,
            boolean inStockOnly,
            boolean featuredOnly,
            boolean discountedOnly,
            ProductStatus status,
            boolean anyStatus,
            String sort) {
    }

    public PanacheQuery<Product> search(ProductQuery query) {
        StringBuilder where = new StringBuilder(" where p.deletedAt is null");
        Map<String, Object> params = new HashMap<>();

        if (query.anyStatus()) {
            if (query.status() != null) {
                where.append(" and p.status = :status");
                params.put("status", query.status());
            }
        } else {
            where.append(" and p.status = :status and c.deletedAt is null and c.enabled = true");
            params.put("status", query.status() != null ? query.status() : ProductStatus.ACTIVE);
        }
        if (query.categoryIds() != null) {
            if (query.categoryIds().isEmpty()) {
                where.append(" and 1 = 0");
            } else {
                where.append(" and p.category.id in :categoryIds");
                params.put("categoryIds", query.categoryIds());
            }
        }
        if (query.brandIds() != null && !query.brandIds().isEmpty()) {
            where.append(" and p.brand.id in :brandIds");
            params.put("brandIds", query.brandIds());
        }
        if (query.minPrice() != null) {
            where.append(" and coalesce(p.discountPrice, p.price) >= :minPrice");
            params.put("minPrice", query.minPrice());
        }
        if (query.maxPrice() != null) {
            where.append(" and coalesce(p.discountPrice, p.price) <= :maxPrice");
            params.put("maxPrice", query.maxPrice());
        }
        if (query.minRating() != null) {
            where.append(" and p.ratingAverage >= :minRating");
            params.put("minRating", query.minRating());
        }
        if (query.inStockOnly()) {
            where.append(" and inv.availableStock > 0");
        }
        if (query.featuredOnly()) {
            where.append(" and p.featured = true");
        }
        if (query.discountedOnly()) {
            where.append(" and p.discountPrice is not null and p.discountPrice < p.price");
        }
        if (query.q() != null && !query.q().isBlank()) {
            where.append(" and (lower(p.name) like :q or lower(p.sku) like :q or lower(b.name) like :q or lower(c.name) like :q)");
            params.put("q", "%" + query.q().trim().toLowerCase() + "%");
        }

        String from = " from Product p join p.category c left join p.brand b left join p.inventory inv";
        String hql = "select p" + from + where + orderBy(query.sort());
        return find(hql, params);
    }

    private String orderBy(String sort) {
        if (sort == null) {
            return " order by p.createdAt desc, p.id desc";
        }
        return switch (sort) {
            case "price_asc" -> " order by coalesce(p.discountPrice, p.price) asc, p.id desc";
            case "price_desc" -> " order by coalesce(p.discountPrice, p.price) desc, p.id desc";
            case "popularity" -> " order by coalesce(inv.soldStock, 0) desc, p.ratingAverage desc, p.ratingCount desc, p.id desc";
            case "rating" -> " order by p.ratingAverage desc, p.ratingCount desc, p.id desc";
            case "discount" -> " order by (p.price - coalesce(p.discountPrice, p.price)) desc, p.id desc";
            case "name_asc" -> " order by p.name asc";
            case "name_desc" -> " order by p.name desc";
            default -> " order by p.createdAt desc, p.id desc";
        };
    }

    public Optional<Product> findByIdNotDeleted(Long id) {
        return find("id = ?1 and deletedAt is null", id).firstResultOptional();
    }

    public Optional<Product> findBySlug(String slug) {
        return find("slug = ?1 and deletedAt is null", slug).firstResultOptional();
    }

    public Optional<Product> findActiveById(Long id) {
        return find("id = ?1 and deletedAt is null and status = ?2", id, ProductStatus.ACTIVE).firstResultOptional();
    }

    public boolean existsBySlug(String slug, Long excludeId) {
        if (excludeId == null) {
            return count("slug = ?1", slug) > 0;
        }
        return count("slug = ?1 and id <> ?2", slug, excludeId) > 0;
    }

    public boolean existsBySku(String sku, Long excludeId) {
        if (excludeId == null) {
            return count("lower(sku) = ?1", sku.toLowerCase()) > 0;
        }
        return count("lower(sku) = ?1 and id <> ?2", sku.toLowerCase(), excludeId) > 0;
    }

    public List<Product> findByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return find("id in ?1 and deletedAt is null", ids).list();
    }

    private static final String STOREFRONT_FROM =
            " from Product p join p.category c left join p.brand b left join p.inventory inv"
                    + " where p.deletedAt is null and p.status = com.ecommerce.enums.ProductStatus.ACTIVE"
                    + " and c.deletedAt is null and c.enabled = true";

    public List<Product> findFeatured(int limit) {
        return find("select p" + STOREFRONT_FROM + " and p.featured = true order by p.ratingAverage desc, p.id desc")
                .page(Page.ofSize(limit)).list();
    }

    public List<Product> findNewArrivals(int limit) {
        return find("select p" + STOREFRONT_FROM + " order by p.createdAt desc, p.id desc")
                .page(Page.ofSize(limit)).list();
    }

    public List<Product> findBestSellers(int limit) {
        return find("select p" + STOREFRONT_FROM
                + " and inv.availableStock > 0 order by coalesce(inv.soldStock, 0) desc, p.ratingAverage desc, p.id desc")
                .page(Page.ofSize(limit)).list();
    }

    public List<Product> findDiscounted(int limit) {
        return find("select p" + STOREFRONT_FROM
                + " and p.discountPrice is not null and p.discountPrice < p.price"
                + " order by (p.price - p.discountPrice) desc, p.id desc")
                .page(Page.ofSize(limit)).list();
    }

    public List<Product> findRelated(Long categoryId, Long excludeProductId, int limit) {
        return find("select p" + STOREFRONT_FROM
                + " and p.category.id = ?1 and p.id <> ?2 and inv.availableStock > 0"
                + " order by p.ratingAverage desc, p.id desc", categoryId, excludeProductId)
                .page(Page.ofSize(limit)).list();
    }

    public long countByStatus(ProductStatus status) {
        return count("deletedAt is null and status = ?1", status);
    }

    public long countAll() {
        return count("deletedAt is null");
    }

    /** Product counts grouped by category id (non-deleted products). */
    @SuppressWarnings("unchecked")
    public Map<Long, Long> countByCategory() {
        List<Object[]> rows = getEntityManager().createQuery(
                "select p.category.id, count(p) from Product p where p.deletedAt is null group by p.category.id", Object[].class)
                .getResultList();
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }

    /** [min effective price, max effective price, product count] for storefront-visible products. */
    public Object[] priceRangeAndCount(List<Long> categoryIds) {
        String categoryFilter = "";
        if (categoryIds != null) {
            if (categoryIds.isEmpty()) {
                return new Object[]{null, null, 0L};
            }
            categoryFilter = " and p.category.id in :categoryIds";
        }
        var query = getEntityManager().createQuery(
                        "select min(coalesce(p.discountPrice, p.price)), max(coalesce(p.discountPrice, p.price)), count(p) "
                                + "from Product p join p.category c left join p.inventory inv "
                                + "where p.deletedAt is null and p.status = :status and c.deletedAt is null and c.enabled = true"
                                + categoryFilter, Object[].class)
                .setParameter("status", ProductStatus.ACTIVE);
        if (categoryIds != null) {
            query.setParameter("categoryIds", categoryIds);
        }
        return query.getSingleResult();
    }

    /** Brand facets: rows of [brandId, brandName, productCount] for storefront-visible products. */
    @SuppressWarnings("unchecked")
    public List<Object[]> brandFacets(List<Long> categoryIds) {
        String categoryFilter = "";
        if (categoryIds != null) {
            if (categoryIds.isEmpty()) {
                return List.of();
            }
            categoryFilter = " and p.category.id in :categoryIds";
        }
        var query = getEntityManager().createQuery(
                        "select b.id, b.name, count(p) from Product p join p.category c join p.brand b left join p.inventory inv "
                                + "where p.deletedAt is null and p.status = :status and c.deletedAt is null and c.enabled = true"
                                + categoryFilter + " group by b.id, b.name order by b.name asc", Object[].class)
                .setParameter("status", ProductStatus.ACTIVE);
        if (categoryIds != null) {
            query.setParameter("categoryIds", categoryIds);
        }
        return query.getResultList();
    }
}
