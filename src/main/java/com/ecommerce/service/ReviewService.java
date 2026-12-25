package com.ecommerce.service;

import com.ecommerce.dto.review.ReviewDtos.HelpfulResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewPageResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewRequest;
import com.ecommerce.dto.review.ReviewDtos.ReviewResponse;
import com.ecommerce.dto.review.ReviewDtos.ReviewSummaryResponse;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductReview;
import com.ecommerce.entity.ReviewHelpfulVote;
import com.ecommerce.entity.ReviewImage;
import com.ecommerce.entity.User;
import com.ecommerce.enums.ReviewStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.ReviewMapper;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.ProductReviewRepository;
import com.ecommerce.repository.ReviewHelpfulVoteRepository;
import com.ecommerce.repository.ReviewImageRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.util.PageResponse;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class ReviewService {

    @Inject
    ProductReviewRepository reviewRepository;

    @Inject
    ReviewImageRepository reviewImageRepository;

    @Inject
    ReviewHelpfulVoteRepository helpfulVoteRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    OrderItemRepository orderItemRepository;

    @Inject
    UserRepository userRepository;

    @Inject
    AuditService auditService;

    @Inject
    NotificationService notificationService;

    // ---- Public / customer ---------------------------------------------------

    @Transactional
    public ReviewPageResponse listForProduct(Long productId, Integer rating, String sort, int page, int size, Long viewerId) {
        Product product = productRepository.findByIdNotDeleted(productId)
                .orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        var query = reviewRepository.findPublishedByProduct(product.id, rating, sort);
        long total = query.count();
        List<ProductReview> reviews = query.page(Page.of(safePage, safeSize)).list();
        List<ReviewResponse> content = toResponses(reviews, viewerId);
        ReviewSummaryResponse summary = summaryFor(product.id);
        return new ReviewPageResponse(summary, PageResponse.of(content, safePage, safeSize, total));
    }

    @Transactional
    public ReviewSummaryResponse summaryFor(Long productId) {
        Object[] aggregate = reviewRepository.aggregateForProduct(productId);
        double avg = aggregate == null || aggregate[0] == null ? 0.0 : ((Number) aggregate[0]).doubleValue();
        long total = aggregate == null || aggregate[1] == null ? 0L : ((Number) aggregate[1]).longValue();
        Map<Integer, Long> distribution = new LinkedHashMap<>();
        Map<Integer, Long> raw = new HashMap<>();
        for (Object[] row : reviewRepository.ratingDistribution(productId)) {
            raw.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
        }
        for (int star = 5; star >= 1; star--) {
            distribution.put(star, raw.getOrDefault(star, 0L));
        }
        return new ReviewSummaryResponse(Math.round(avg * 10.0) / 10.0, total, distribution);
    }

    @Transactional
    public ReviewResponse create(Long userId, Long productId, ReviewRequest request) {
        Product product = productRepository.findByIdNotDeleted(productId)
                .orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
        User user = userRepository.findActiveById(userId)
                .orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
        if (reviewRepository.findByUserAndProduct(userId, productId).isPresent()) {
            throw ApiException.conflict("REVIEW_ALREADY_EXISTS", "You have already reviewed this product");
        }
        List<OrderItem> purchases = orderItemRepository.findDeliveredOrderItem(userId, productId);
        if (purchases.isEmpty()) {
            throw ApiException.forbidden("Only customers who have received this product can review it");
        }
        ProductReview review = new ProductReview();
        review.product = product;
        review.user = user;
        review.orderId = purchases.get(0).order.id;
        review.verifiedPurchase = true;
        review.status = ReviewStatus.PUBLISHED;
        applyReviewFields(review, request);
        reviewRepository.persist(review);
        reviewRepository.flush();
        saveImages(review, request.imageUrls());
        return ReviewMapper.toResponse(review, reviewImageRepository.findByReviewId(review.id), false, true);
    }

    @Transactional
    public ReviewResponse update(Long userId, Long reviewId, ReviewRequest request) {
        ProductReview review = reviewRepository.findByIdNotDeleted(reviewId)
                .orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "Review not found"));
        if (!review.user.id.equals(userId)) {
            throw ApiException.forbidden("You can only edit your own review");
        }
        applyReviewFields(review, request);
        reviewRepository.flush();
        reviewImageRepository.delete("review.id = ?1", review.id);
        saveImages(review, request.imageUrls());
        return ReviewMapper.toResponse(review, reviewImageRepository.findByReviewId(review.id), false, true);
    }

    @Transactional
    public void deleteOwn(Long userId, Long reviewId) {
        ProductReview review = reviewRepository.findByIdNotDeleted(reviewId)
                .orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "Review not found"));
        if (!review.user.id.equals(userId)) {
            throw ApiException.forbidden("You can only delete your own review");
        }
        review.deletedAt = Instant.now();
    }

    @Transactional
    public HelpfulResponse toggleHelpful(Long userId, Long reviewId) {
        ProductReview review = reviewRepository.findByIdNotDeleted(reviewId)
                .filter(r -> r.status == ReviewStatus.PUBLISHED)
                .orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "Review not found"));
        ReviewHelpfulVote existing = helpfulVoteRepository.findByReviewAndUser(reviewId, userId).orElse(null);
        boolean helpful;
        if (existing != null) {
            helpfulVoteRepository.delete(existing);
            review.helpfulCount = Math.max(0, review.helpfulCount - 1);
            helpful = false;
        } else {
            ReviewHelpfulVote vote = new ReviewHelpfulVote();
            vote.review = review;
            vote.userId = userId;
            helpfulVoteRepository.persist(vote);
            review.helpfulCount = review.helpfulCount + 1;
            helpful = true;
        }
        return new HelpfulResponse(review.id, review.helpfulCount, helpful);
    }

    @Transactional
    public ReviewResponse myReviewForProduct(Long userId, Long productId) {
        ProductReview review = reviewRepository.findByUserAndProduct(userId, productId).orElse(null);
        if (review == null) {
            return null;
        }
        return toResponses(List.of(review), userId).get(0);
    }

    // ---- Admin moderation ----------------------------------------------------

    @Transactional
    public PageResponse<ReviewResponse> adminList(String q, ReviewStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        var query = reviewRepository.search(q, status);
        long total = query.count();
        List<ProductReview> reviews = query.page(Page.of(safePage, safeSize)).list();
        return PageResponse.of(toResponses(reviews, null), safePage, safeSize, total);
    }

    @Transactional
    public ReviewResponse adminUpdateStatus(Long reviewId, ReviewStatus status, Long adminId) {
        ProductReview review = reviewRepository.findByIdNotDeleted(reviewId)
                .orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "Review not found"));
        ReviewStatus previous = review.status;
        review.status = status;
        auditService.log(adminId, "REVIEW_MODERATED", "Review", String.valueOf(review.id),
                "Review " + review.id + " status changed from " + previous + " to " + status);
        return toResponses(List.of(review), null).get(0);
    }

    @Transactional
    public void adminDelete(Long reviewId, Long adminId) {
        ProductReview review = reviewRepository.findByIdNotDeleted(reviewId)
                .orElseThrow(() -> ApiException.notFound("REVIEW_NOT_FOUND", "Review not found"));
        review.deletedAt = Instant.now();
        auditService.log(adminId, "REVIEW_DELETED", "Review", String.valueOf(review.id),
                "Review " + review.id + " deleted by moderator");
    }

    // ---- Helpers -------------------------------------------------------------

    private void applyReviewFields(ProductReview review, ReviewRequest request) {
        review.rating = request.rating();
        review.title = request.title() == null || request.title().isBlank() ? null : request.title().trim();
        review.comment = request.comment().trim();
    }

    private void saveImages(ProductReview review, List<String> imageUrls) {
        if (imageUrls == null || imageUrls.isEmpty()) {
            return;
        }
        List<String> unique = imageUrls.stream().map(String::trim).distinct().limit(3).toList();
        int order = 0;
        for (String url : unique) {
            ReviewImage image = new ReviewImage();
            image.review = review;
            image.imageUrl = url;
            image.sortOrder = order++;
            reviewImageRepository.persist(image);
        }
    }

    private List<ReviewResponse> toResponses(List<ProductReview> reviews, Long viewerId) {
        if (reviews.isEmpty()) {
            return List.of();
        }
        List<Long> ids = reviews.stream().map(r -> r.id).toList();
        Map<Long, List<ReviewImage>> imagesByReview = reviewImageRepository.findByReviewIds(ids).stream()
                .collect(Collectors.groupingBy(i -> i.review.id));
        Set<Long> helpfulIds = viewerId == null ? Set.of()
                : helpfulVoteRepository.findByUserAndReviewIds(viewerId, ids).stream()
                .map(v -> v.review.id).collect(Collectors.toCollection(HashSet::new));
        List<ReviewResponse> responses = new ArrayList<>(reviews.size());
        for (ProductReview review : reviews) {
            boolean helpfulByMe = helpfulIds.contains(review.id);
            boolean ownedByMe = viewerId != null && review.user != null && viewerId.equals(review.user.id);
            responses.add(ReviewMapper.toResponse(review, imagesByReview.getOrDefault(review.id, List.of()),
                    helpfulByMe, ownedByMe));
        }
        return responses;
    }
}
