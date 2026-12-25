package com.ecommerce.repository;

import com.ecommerce.entity.Cart;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@ApplicationScoped
public class CartRepository implements PanacheRepository<Cart> {

    public Optional<Cart> findByUserId(Long userId) {
        return find("user.id = ?1", userId).firstResultOptional();
    }

    public Optional<Cart> findByUserIdForUpdate(Long userId) {
        return find("user.id = ?1", userId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Cart> findByGuestToken(String guestToken) {
        return find("guestToken", guestToken).firstResultOptional();
    }

    public Optional<Cart> findByGuestTokenForUpdate(String guestToken) {
        return find("guestToken", guestToken).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }
}
