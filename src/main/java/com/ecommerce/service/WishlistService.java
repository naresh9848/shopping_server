package com.ecommerce.service;

import com.ecommerce.dto.cart.CartDtos.WishlistItemResponse;
import com.ecommerce.dto.cart.CartDtos.WishlistResponse;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.User;
import com.ecommerce.entity.Wishlist;
import com.ecommerce.entity.WishlistItem;
import com.ecommerce.enums.ProductStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.CatalogMapper;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.repository.WishlistItemRepository;
import com.ecommerce.repository.WishlistRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class WishlistService {

    @Inject
    WishlistRepository wishlistRepository;

    @Inject
    WishlistItemRepository wishlistItemRepository;

    @Inject
    ProductRepository productRepository;

    @Inject
    UserRepository userRepository;

    @Transactional
    public WishlistResponse get(Long userId) {
        Wishlist wishlist = wishlistRepository.findByUserId(userId).orElse(null);
        return toResponse(wishlist);
    }

    @Transactional
    public WishlistResponse add(Long userId, Long productId) {
        Product product = productRepository.findByIdNotDeleted(productId)
                .orElseThrow(() -> ApiException.notFound("PRODUCT_NOT_FOUND", "Product not found"));
        if (product.status != ProductStatus.ACTIVE) {
            throw ApiException.badRequest("PRODUCT_UNAVAILABLE", "This product is not available");
        }
        Wishlist wishlist = getOrCreate(userId);
        if (wishlistItemRepository.findByWishlistAndProduct(wishlist.id, productId).isEmpty()) {
            WishlistItem item = new WishlistItem();
            item.wishlist = wishlist;
            item.product = product;
            wishlistItemRepository.persist(item);
            wishlistItemRepository.flush();
        }
        return toResponse(wishlist);
    }

    @Transactional
    public WishlistResponse remove(Long userId, Long productId) {
        Wishlist wishlist = wishlistRepository.findByUserId(userId).orElse(null);
        if (wishlist != null) {
            wishlistItemRepository.deleteByWishlistAndProduct(wishlist.id, productId);
        }
        return toResponse(wishlist);
    }

    @Transactional
    public boolean contains(Long userId, Long productId) {
        return wishlistRepository.findByUserId(userId)
                .flatMap(w -> wishlistItemRepository.findByWishlistAndProduct(w.id, productId))
                .isPresent();
    }

    private Wishlist getOrCreate(Long userId) {
        Wishlist existing = wishlistRepository.findByUserId(userId).orElse(null);
        if (existing != null) {
            return existing;
        }
        User user = userRepository.findActiveById(userId).orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
        Wishlist wishlist = new Wishlist();
        wishlist.user = user;
        wishlistRepository.persist(wishlist);
        wishlistRepository.flush();
        return wishlist;
    }

    private WishlistResponse toResponse(Wishlist wishlist) {
        if (wishlist == null) {
            return new WishlistResponse(List.of(), 0);
        }
        List<WishlistItem> items = wishlistItemRepository.findByWishlistIdWithProduct(wishlist.id);
        List<WishlistItemResponse> responses = items.stream()
                .map(item -> new WishlistItemResponse(item.id, CatalogMapper.toSummary(item.product), item.createdAt))
                .toList();
        return new WishlistResponse(responses, responses.size());
    }
}
