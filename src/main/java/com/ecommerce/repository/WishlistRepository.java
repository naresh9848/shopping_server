package com.ecommerce.repository;

import com.ecommerce.entity.Wishlist;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class WishlistRepository implements PanacheRepository<Wishlist> {

    public Optional<Wishlist> findByUserId(Long userId) {
        return find("user.id = ?1", userId).firstResultOptional();
    }
}
