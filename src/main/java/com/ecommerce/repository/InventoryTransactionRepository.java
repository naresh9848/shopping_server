package com.ecommerce.repository;

import com.ecommerce.entity.InventoryTransaction;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class InventoryTransactionRepository implements PanacheRepository<InventoryTransaction> {

    public PanacheQuery<InventoryTransaction> findByProduct(Long productId) {
        return find("product.id = ?1 order by createdAt desc, id desc", productId);
    }

    public List<InventoryTransaction> findByOrder(Long orderId) {
        return find("orderId = ?1 order by id asc", orderId).list();
    }

    public PanacheQuery<InventoryTransaction> findAllRecent() {
        return find("order by createdAt desc, id desc");
    }
}
