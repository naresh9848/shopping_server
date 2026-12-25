package com.ecommerce.repository;

import com.ecommerce.entity.OrderItem;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class OrderItemRepository implements PanacheRepository<OrderItem> {

    public List<OrderItem> findByOrderId(Long orderId) {
        return find("order.id = ?1 order by id asc", orderId).list();
    }

    public long countDeliveredPurchases(Long userId, Long productId) {
        return find("select oi from OrderItem oi join oi.order o where o.user.id = ?1 and oi.product.id = ?2 "
                + "and o.status in (com.ecommerce.enums.OrderStatus.DELIVERED, com.ecommerce.enums.OrderStatus.RETURN_REQUESTED, com.ecommerce.enums.OrderStatus.RETURNED, com.ecommerce.enums.OrderStatus.REFUNDED)",
                userId, productId).count();
    }

    public List<OrderItem> findDeliveredOrderItem(Long userId, Long productId) {
        return find("select oi from OrderItem oi join fetch oi.order o where o.user.id = ?1 and oi.product.id = ?2 "
                + "and o.status in (com.ecommerce.enums.OrderStatus.DELIVERED, com.ecommerce.enums.OrderStatus.RETURN_REQUESTED, com.ecommerce.enums.OrderStatus.RETURNED, com.ecommerce.enums.OrderStatus.REFUNDED) "
                + "order by o.deliveredAt desc", userId, productId).list();
    }
}
