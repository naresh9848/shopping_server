package com.ecommerce.repository;

import com.ecommerce.entity.CartEvent;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class CartEventRepository implements PanacheRepository<CartEvent> {

    /** A signed-in customer is identified by user id; an anonymous shopper by browser visitor id. */
    private static final String SHOPPER_KEY =
            "CASE WHEN user_id IS NOT NULL THEN 'u:' || user_id ELSE 'v:' || COALESCE(visitor_id, 'unknown') END";

    public long countEvents() {
        return toLong(getEntityManager().createNativeQuery("SELECT COUNT(*) FROM cart_events").getSingleResult());
    }

    public long countEvents(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(*) FROM cart_events WHERE created_at >= :from AND created_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    public long countDistinctShoppers() {
        return toLong(getEntityManager().createNativeQuery(
                "SELECT COUNT(DISTINCT " + SHOPPER_KEY + ") FROM cart_events").getSingleResult());
    }

    public long countDistinctShoppers(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(DISTINCT " + SHOPPER_KEY + ") FROM cart_events "
                                + "WHERE created_at >= :from AND created_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    public long countDistinctCustomers() {
        return toLong(getEntityManager().createNativeQuery(
                "SELECT COUNT(DISTINCT user_id) FROM cart_events WHERE user_id IS NOT NULL").getSingleResult());
    }

    public long countDistinctCustomers(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(DISTINCT user_id) FROM cart_events "
                                + "WHERE user_id IS NOT NULL AND created_at >= :from AND created_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    /** Daily rows: [String yyyy-MM-dd, Long events, Long shoppers, Long customers]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> dailyStats(Instant from, Instant to) {
        return getEntityManager().createNativeQuery(
                        "SELECT TO_CHAR(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS day, COUNT(*) AS adds, "
                                + "COUNT(DISTINCT " + SHOPPER_KEY + ") AS shoppers, "
                                + "COUNT(DISTINCT user_id) AS customers "
                                + "FROM cart_events WHERE created_at >= :from AND created_at < :to "
                                + "GROUP BY 1 ORDER BY 1")
                .setParameter("from", from).setParameter("to", to).getResultList();
    }

    /** Top added products: [Long productId, String productName, Long actions, Long units, Long shoppers]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> topProducts(Instant from, Instant to, int limit) {
        return getEntityManager().createNativeQuery(
                        "SELECT product_id, product_name, COUNT(*) AS adds, COALESCE(SUM(quantity), 0) AS units, "
                                + "COUNT(DISTINCT " + SHOPPER_KEY + ") AS shoppers "
                                + "FROM cart_events WHERE created_at >= :from AND created_at < :to "
                                + "GROUP BY product_id, product_name ORDER BY adds DESC, units DESC, product_name ASC "
                                + "LIMIT :lim")
                .setParameter("from", from).setParameter("to", to).setParameter("lim", limit)
                .getResultList();
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
