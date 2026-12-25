package com.ecommerce.repository;

import com.ecommerce.entity.WishlistItem;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class WishlistItemRepository implements PanacheRepository<WishlistItem> {

    public List<WishlistItem> findByWishlistIdWithProduct(Long wishlistId) {
        return find("select wi from WishlistItem wi join fetch wi.product p join fetch p.category left join fetch p.brand left join fetch p.inventory where wi.wishlist.id = ?1 order by wi.createdAt desc, wi.id desc", wishlistId).list();
    }

    public Optional<WishlistItem> findByWishlistAndProduct(Long wishlistId, Long productId) {
        return find("wishlist.id = ?1 and product.id = ?2", wishlistId, productId).firstResultOptional();
    }

    public long deleteByWishlistAndProduct(Long wishlistId, Long productId) {
        return delete("wishlist.id = ?1 and product.id = ?2", wishlistId, productId);
    }
}
