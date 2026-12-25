package com.ecommerce.repository;

import com.ecommerce.entity.ProductReview;
import com.ecommerce.enums.ReviewStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ProductReviewRepository implements PanacheRepository<ProductReview> {

    public PanacheQuery<ProductReview> findPublishedByProduct(Long productId, Integer rating, String sort) {
        StringBuilder hql = new StringBuilder("select r from ProductReview r join fetch r.user u "
                + "where r.product.id = :productId and r.deletedAt is null and r.status = :status");
        Map<String, Object> params = new HashMap<>();
        params.put("productId", productId);
        params.put("status", ReviewStatus.PUBLISHED);
        if (rating != null) {
            hql.append(" and r.rating = :rating");
            params.put("rating", rating);
        }
        hql.append(orderBy(sort));
        return find(hql.toString(), params);
    }

    private String orderBy(String sort) {
        if (sort == null) {
            return " order by r.createdAt desc, r.id desc";
        }
        return switch (sort) {
            case "helpful" -> " order by r.helpfulCount desc, r.createdAt desc";
            case "rating_desc" -> " order by r.rating desc, r.createdAt desc";
            case "rating_asc" -> " order by r.rating asc, r.createdAt desc";
            default -> " order by r.createdAt desc, r.id desc";
        };
    }

    public Optional<ProductReview> findByUserAndProduct(Long userId, Long productId) {
        return find("user.id = ?1 and product.id = ?2 and deletedAt is null", userId, productId).firstResultOptional();
    }

    public Optional<ProductReview> findByIdNotDeleted(Long id) {
        return find("id = ?1 and deletedAt is null", id).firstResultOptional();
    }

    /** Returns [avgRating (Double), count (Long)] for published reviews of a product. */
    public Object[] aggregateForProduct(Long productId) {
        Object[] row = getEntityManager().createQuery(
                        "select coalesce(avg(r.rating), 0), count(r) from ProductReview r "
                                + "where r.product.id = :productId and r.deletedAt is null and r.status = :status", Object[].class)
                .setParameter("productId", productId).setParameter("status", ReviewStatus.PUBLISHED)
                .getSingleResult();
        return row;
    }

    /** Rating distribution rows [rating (Integer), count (Long)] for a product. */
    @SuppressWarnings("unchecked")
    public List<Object[]> ratingDistribution(Long productId) {
        return getEntityManager().createQuery(
                        "select r.rating, count(r) from ProductReview r where r.product.id = :productId "
                                + "and r.deletedAt is null and r.status = :status group by r.rating", Object[].class)
                .setParameter("productId", productId).setParameter("status", ReviewStatus.PUBLISHED)
                .getResultList();
    }

    public List<ProductReview> findRecentPublished(int limit) {
        return find("select r from ProductReview r join fetch r.user join fetch r.product "
                + "where r.deletedAt is null and r.status = ?1 and r.rating >= 4 order by r.helpfulCount desc, r.createdAt desc",
                ReviewStatus.PUBLISHED).page(Page.ofSize(limit)).list();
    }

    public PanacheQuery<ProductReview> search(String q, ReviewStatus status) {
        StringBuilder filter = new StringBuilder(" where r.deletedAt is null");
        Map<String, Object> params = new HashMap<>();
        if (status != null) {
            filter.append(" and r.status = :status");
            params.put("status", status);
        }
        if (q != null && !q.isBlank()) {
            filter.append(" and (lower(r.comment) like :q or lower(r.title) like :q or lower(u.email) like :q or lower(p.name) like :q)");
            params.put("q", "%" + q.trim().toLowerCase() + "%");
        }
        String base = " from ProductReview r join r.user u join r.product p";
        String hql = "select r" + base + filter + " order by r.createdAt desc, r.id desc";
        return find(hql, params);
    }
}
