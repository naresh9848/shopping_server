package com.ecommerce.mapper;

import com.ecommerce.dto.review.ReviewDtos.ReviewResponse;
import com.ecommerce.entity.ProductReview;
import com.ecommerce.entity.ReviewImage;

import java.util.List;

public final class ReviewMapper {

    private ReviewMapper() {
    }

    public static ReviewResponse toResponse(ProductReview review, List<ReviewImage> images,
                                            boolean helpfulByMe, boolean ownedByMe) {
        List<String> urls = images == null ? List.of() : images.stream().map(i -> i.imageUrl).toList();
        return new ReviewResponse(
                review.id,
                review.product != null ? review.product.id : null,
                review.product != null ? review.product.name : null,
                review.user != null ? review.user.id : null,
                review.user != null ? review.user.fullName : "Customer",
                review.user != null ? review.user.profileImageUrl : null,
                review.rating,
                review.title,
                review.comment,
                review.verifiedPurchase,
                review.helpfulCount,
                helpfulByMe,
                ownedByMe,
                review.status.name(),
                urls,
                review.createdAt,
                review.updatedAt);
    }
}
