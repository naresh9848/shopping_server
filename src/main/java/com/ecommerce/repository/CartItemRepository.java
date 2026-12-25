package com.ecommerce.repository;

import com.ecommerce.entity.CartItem;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class CartItemRepository implements PanacheRepository<CartItem> {

    public List<CartItem> findByCartId(Long cartId) {
        return find("cart.id = ?1 order by id asc", cartId).list();
    }

    public List<CartItem> findByCartIdWithProduct(Long cartId) {
        return find("select ci from CartItem ci join fetch ci.product p join fetch p.category left join fetch p.inventory where ci.cart.id = ?1 order by ci.id asc", cartId).list();
    }

    public Optional<CartItem> findByIdAndCart(Long id, Long cartId) {
        return find("id = ?1 and cart.id = ?2", id, cartId).firstResultOptional();
    }

    public Optional<CartItem> findByCartAndVariant(Long cartId, Long productId, String size, String color) {
        return find("cart.id = ?1 and product.id = ?2 and coalesce(size, '') = ?3 and coalesce(color, '') = ?4",
                cartId, productId, size == null ? "" : size, color == null ? "" : color).firstResultOptional();
    }

    public long deleteByCartId(Long cartId) {
        return delete("cart.id", cartId);
    }
}
