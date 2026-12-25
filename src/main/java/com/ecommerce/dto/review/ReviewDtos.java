package com.ecommerce.dto.review;

import com.ecommerce.util.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ReviewDtos {

    private ReviewDtos() {
    }

    public record ReviewRequest(
            @Min(value = 1, message = "Rating must be between 1 and 5")
            @Max(value = 5, message = "Rating must be between 1 and 5")
            int rating,

            @Size(max = 150, message = "Title must be at most 150 characters")
            String title,

            @NotBlank(message = "Review comment is required")
            @Size(min = 3, max = 3000, message = "Review must be between 3 and 3000 characters")
            String comment,

            @Size(max = 3, message = "You can attach up to 3 images")
            List<@NotBlank(message = "Image URL cannot be blank") @Size(max = 1000) String> imageUrls) {
    }

    public record ReviewResponse(
            Long id,
            Long productId,
            String productName,
            Long userId,
            String userName,
            String userAvatarUrl,
            int rating,
            String title,
            String comment,
            boolean verifiedPurchase,
            int helpfulCount,
            boolean helpfulByMe,
            boolean ownedByMe,
            String status,
            List<String> imageUrls,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ReviewSummaryResponse(
            double averageRating,
            long totalReviews,
            Map<Integer, Long> ratingDistribution) {
    }

    public record ReviewPageResponse(
            ReviewSummaryResponse summary,
            PageResponse<ReviewResponse> reviews) {
    }

    public record HelpfulResponse(
            Long reviewId,
            int helpfulCount,
            boolean helpfulByMe) {
    }
}
