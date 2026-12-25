package com.ecommerce.repository;

import com.ecommerce.entity.ReviewImage;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class ReviewImageRepository implements PanacheRepository<ReviewImage> {

    public List<ReviewImage> findByReviewId(Long reviewId) {
        return find("review.id = ?1 order by sortOrder asc, id asc", reviewId).list();
    }

    public List<ReviewImage> findByReviewIds(List<Long> reviewIds) {
        if (reviewIds == null || reviewIds.isEmpty()) {
            return List.of();
        }
        return find("review.id in ?1 order by sortOrder asc, id asc", reviewIds).list();
    }
}
