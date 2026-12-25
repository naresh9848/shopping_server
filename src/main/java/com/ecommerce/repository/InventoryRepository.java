package com.ecommerce.repository;

import com.ecommerce.entity.Inventory;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Inventory data access. Stock mutations use atomic conditional SQL updates so concurrent
 * checkouts can never oversell, regardless of isolation level.
 */
@ApplicationScoped
public class InventoryRepository implements PanacheRepository<Inventory> {

    public Optional<Inventory> findByProductId(Long productId) {
        return find("product.id = ?1", productId).firstResultOptional();
    }

    public Optional<Inventory> findByProductIdForUpdate(Long productId) {
        return find("product.id = ?1", productId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public List<Inventory> findByProductIds(List<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return find("product.id in ?1", productIds).list();
    }

    /** Re-reads the row from the database, discarding any stale cached state in the persistence context. */
    public Inventory reload(Long productId) {
        Inventory inventory = find("product.id = ?1", productId).firstResult();
        if (inventory != null) {
            getEntityManager().refresh(inventory);
        }
        return inventory;
    }

    // ---- Atomic stock mutations -------------------------------------------------

    public int reserve(Long productId, int qty) {
        return getEntityManager().createNativeQuery(
                        "UPDATE inventory SET available_stock = available_stock - :qty, "
                                + "reserved_stock = reserved_stock + :qty, updated_at = now() "
                                + "WHERE product_id = :pid AND available_stock >= :qty")
                .setParameter("qty", qty).setParameter("pid", productId).executeUpdate();
    }

    public int releaseReservation(Long productId, int qty) {
        return getEntityManager().createNativeQuery(
                        "UPDATE inventory SET available_stock = available_stock + :qty, "
                                + "reserved_stock = reserved_stock - :qty, updated_at = now() "
                                + "WHERE product_id = :pid AND reserved_stock >= :qty")
                .setParameter("qty", qty).setParameter("pid", productId).executeUpdate();
    }

    /** Converts a reservation into a sale (online payment confirmed, or COD delivery). */
    public int confirmReservedSale(Long productId, int qty) {
        return getEntityManager().createNativeQuery(
                        "UPDATE inventory SET reserved_stock = reserved_stock - :qty, "
                                + "sold_stock = sold_stock + :qty, updated_at = now() "
                                + "WHERE product_id = :pid AND reserved_stock >= :qty")
                .setParameter("qty", qty).setParameter("pid", productId).executeUpdate();
    }

    /** Immediate sale without prior reservation (COD orders). */
    public int directSale(Long productId, int qty) {
        return getEntityManager().createNativeQuery(
                        "UPDATE inventory SET available_stock = available_stock - :qty, "
                                + "sold_stock = sold_stock + :qty, updated_at = now() "
                                + "WHERE product_id = :pid AND available_stock >= :qty")
                .setParameter("qty", qty).setParameter("pid", productId).executeUpdate();
    }

    /** Restocks a sold unit (order cancellation before dispatch, or a received return). */
    public int restockSold(Long productId, int qty) {
        return getEntityManager().createNativeQuery(
                        "UPDATE inventory SET available_stock = available_stock + :qty, "
                                + "sold_stock = GREATEST(sold_stock - :qty, 0), updated_at = now() "
                                + "WHERE product_id = :pid")
                .setParameter("qty", qty).setParameter("pid", productId).executeUpdate();
    }

    /** Directly adds or removes available stock (admin adjustment, new stock). */
    public int adjustAvailable(Long productId, int delta) {
        return getEntityManager().createNativeQuery(
                        "UPDATE inventory SET available_stock = available_stock + :delta, updated_at = now() "
                                + "WHERE product_id = :pid AND available_stock + :delta >= 0")
                .setParameter("delta", delta).setParameter("pid", productId).executeUpdate();
    }

    // ---- Queries for admin ------------------------------------------------------

    public PanacheQuery<Inventory> search(String q, boolean lowStockOnly) {
        StringBuilder hql = new StringBuilder("select i from Inventory i join fetch i.product p where p.deletedAt is null");
        Map<String, Object> params = new HashMap<>();
        if (lowStockOnly) {
            hql.append(" and i.availableStock <= i.lowStockThreshold");
        }
        if (q != null && !q.isBlank()) {
            hql.append(" and (lower(p.name) like :q or lower(p.sku) like :q)");
            params.put("q", "%" + q.trim().toLowerCase() + "%");
        }
        hql.append(" order by i.availableStock asc, p.name asc");
        return find(hql.toString(), params);
    }

    public List<Inventory> findLowStock(int limit) {
        return find("select i from Inventory i join fetch i.product p where p.deletedAt is null "
                + "and p.status = ?1 and i.availableStock <= i.lowStockThreshold "
                + "order by i.availableStock asc", com.ecommerce.enums.ProductStatus.ACTIVE)
                .page(io.quarkus.panache.common.Page.ofSize(limit)).list();
    }

    public long countLowStock() {
        return getEntityManager().createQuery(
                        "select count(i) from Inventory i join i.product p where p.deletedAt is null "
                                + "and p.status = :status and i.availableStock <= i.lowStockThreshold", Long.class)
                .setParameter("status", com.ecommerce.enums.ProductStatus.ACTIVE)
                .getSingleResult();
    }

    public long totalAvailableUnits() {
        Object result = getEntityManager().createQuery(
                "select coalesce(sum(i.availableStock), 0) from Inventory i join i.product p where p.deletedAt is null")
                .getSingleResult();
        return result == null ? 0 : ((Number) result).longValue();
    }
}
