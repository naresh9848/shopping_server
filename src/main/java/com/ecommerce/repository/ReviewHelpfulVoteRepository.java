package com.ecommerce.repository;

import com.ecommerce.entity.ReviewHelpfulVote;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ReviewHelpfulVoteRepository implements PanacheRepository<ReviewHelpfulVote> {

    public Optional<ReviewHelpfulVote> findByReviewAndUser(Long reviewId, Long userId) {
        return find("review.id = ?1 and userId = ?2", reviewId, userId).firstResultOptional();
    }

    public List<ReviewHelpfulVote> findByUserAndReviewIds(Long userId, List<Long> reviewIds) {
        if (reviewIds == null || reviewIds.isEmpty()) {
            return List.of();
        }
        return find("userId = ?1 and review.id in ?2", userId, reviewIds).list();
    }
}
