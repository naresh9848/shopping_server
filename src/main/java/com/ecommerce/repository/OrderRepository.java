package com.ecommerce.repository;

import com.ecommerce.entity.Order;
import com.ecommerce.enums.OrderStatus;
import com.ecommerce.enums.PaymentStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class OrderRepository implements PanacheRepository<Order> {

    public record OrderQuery(String q, OrderStatus status, PaymentStatus paymentStatus, Instant from, Instant to) {
    }

    public Optional<Order> findByIdAndUser(Long id, Long userId) {
        return find("id = ?1 and user.id = ?2 and deletedAt is null", id, userId).firstResultOptional();
    }

    public Optional<Order> findByIdForUpdate(Long id) {
        return find("id = ?1 and deletedAt is null", id).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Order> findByOrderNumber(String orderNumber) {
        return find("orderNumber = ?1 and deletedAt is null", orderNumber).firstResultOptional();
    }

    public PanacheQuery<Order> findByUser(Long userId, OrderStatus status) {
        if (status != null) {
            return find("user.id = ?1 and status = ?2 and deletedAt is null order by placedAt desc, id desc", userId, status);
        }
        return find("user.id = ?1 and deletedAt is null order by placedAt desc, id desc", userId);
    }

    public PanacheQuery<Order> search(OrderQuery query) {
        StringBuilder hql = new StringBuilder("select o from Order o join o.user u where o.deletedAt is null");
        Map<String, Object> params = new HashMap<>();
        StringBuilder filter = new StringBuilder();
        if (query.status() != null) {
            filter.append(" and o.status = :status");
            params.put("status", query.status());
        }
        if (query.paymentStatus() != null) {
            filter.append(" and o.paymentStatus = :paymentStatus");
            params.put("paymentStatus", query.paymentStatus());
        }
        if (query.from() != null) {
            filter.append(" and o.placedAt >= :from");
            params.put("from", query.from());
        }
        if (query.to() != null) {
            filter.append(" and o.placedAt < :to");
            params.put("to", query.to());
        }
        if (query.q() != null && !query.q().isBlank()) {
            filter.append(" and (lower(o.orderNumber) like :q or lower(u.email) like :q or lower(u.fullName) like :q or u.phone like :q)");
            params.put("q", "%" + query.q().trim().toLowerCase() + "%");
        }
        hql.append(filter).append(" order by o.placedAt desc, o.id desc");
        return find(hql.toString(), params);
    }

    public List<Order> findPendingExpired(Instant now) {
        return find("status = ?1 and paymentExpiresAt is not null and paymentExpiresAt < ?2 and deletedAt is null",
                OrderStatus.PENDING, now).list();
    }

    public List<Order> findRecent(int limit) {
        return find("select o from Order o join fetch o.user order by o.placedAt desc, o.id desc")
                .page(Page.ofSize(limit)).list();
    }

    public long countByStatus(OrderStatus status) {
        return count("status = ?1 and deletedAt is null", status);
    }

    public long countPaidOrders() {
        return count("deletedAt is null and status not in (?1, ?2) and paymentStatus in (?3, ?4)",
                OrderStatus.CANCELLED, OrderStatus.PENDING, PaymentStatus.PAID, PaymentStatus.PARTIALLY_REFUNDED);
    }

    public long countOrdersBetween(Instant from, Instant to) {
        return count("deletedAt is null and placedAt >= ?1 and placedAt < ?2", from, to);
    }

    /**
     * Gross product revenue from paid orders placed in [from, to). Fully refunded orders are still
     * included here (their refunds are subtracted separately to obtain net revenue).
     */
    public BigDecimal sumPaidRevenue(Instant from, Instant to) {
        BigDecimal result = getEntityManager().createQuery(
                        "select coalesce(sum(o.grandTotal), 0) from Order o where o.deletedAt is null "
                                + "and o.status <> :cancelled and o.placedAt >= :from and o.placedAt < :to "
                                + "and o.paymentStatus in (:paid, :partial, :refunded)", BigDecimal.class)
                .setParameter("cancelled", OrderStatus.CANCELLED)
                .setParameter("paid", PaymentStatus.PAID)
                .setParameter("partial", PaymentStatus.PARTIALLY_REFUNDED)
                .setParameter("refunded", PaymentStatus.REFUNDED)
                .setParameter("from", from).setParameter("to", to)
                .getSingleResult();
        return result == null ? BigDecimal.ZERO : result;
    }

    /** Daily sales rows: [java.sql.Date day, Long orders, BigDecimal revenue]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> dailySales(Instant from, Instant to) {
        return getEntityManager().createNativeQuery(
                        "SELECT CAST(placed_at AS date) AS day, COUNT(*) AS order_count, COALESCE(SUM(grand_total), 0) AS revenue "
                                + "FROM orders WHERE deleted_at IS NULL AND placed_at >= :from AND placed_at < :to "
                                + "AND status <> 'CANCELLED' AND payment_status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED') "
                                + "GROUP BY CAST(placed_at AS date) ORDER BY day")
                .setParameter("from", from).setParameter("to", to).getResultList();
    }

    /** Monthly sales rows: [String yyyy-MM, Long orders, BigDecimal revenue]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> monthlySales(Instant from, Instant to) {
        return getEntityManager().createNativeQuery(
                        "SELECT TO_CHAR(placed_at, 'YYYY-MM') AS month, COUNT(*) AS order_count, COALESCE(SUM(grand_total), 0) AS revenue "
                                + "FROM orders WHERE deleted_at IS NULL AND placed_at >= :from AND placed_at < :to "
                                + "AND status <> 'CANCELLED' AND payment_status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED') "
                                + "GROUP BY TO_CHAR(placed_at, 'YYYY-MM') ORDER BY month")
                .setParameter("from", from).setParameter("to", to).getResultList();
    }

    /**
     * Top selling products: [Long productId, String productName, Long unitsSold, BigDecimal revenue].
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> topSellingProducts(Instant from, Instant to, int limit) {
        return getEntityManager().createNativeQuery(
                        "SELECT oi.product_id, oi.product_name, SUM(oi.quantity) AS units, SUM(oi.line_total) AS revenue "
                                + "FROM order_items oi JOIN orders o ON o.id = oi.order_id "
                                + "WHERE o.deleted_at IS NULL AND o.placed_at >= :from AND o.placed_at < :to "
                                + "AND o.status NOT IN ('CANCELLED', 'PENDING') "
                                + "AND o.payment_status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED') "
                                + "GROUP BY oi.product_id, oi.product_name ORDER BY units DESC, revenue DESC LIMIT :lim")
                .setParameter("from", from).setParameter("to", to).setParameter("lim", limit)
                .getResultList();
    }

    public long countAll() {
        return count("deletedAt is null");
    }

    public long countDistinctCustomers() {
        return toLong(getEntityManager().createNativeQuery(
                "SELECT COUNT(DISTINCT user_id) FROM orders WHERE deleted_at IS NULL").getSingleResult());
    }

    public long countDistinctCustomers(Instant from, Instant to) {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(DISTINCT user_id) FROM orders "
                                + "WHERE deleted_at IS NULL AND placed_at >= :from AND placed_at < :to")
                .setParameter("from", from).setParameter("to", to).getSingleResult());
    }

    public long countRepeatCustomers() {
        return toLong(getEntityManager().createNativeQuery(
                        "SELECT COUNT(*) FROM (SELECT user_id FROM orders WHERE deleted_at IS NULL "
                                + "GROUP BY user_id HAVING COUNT(*) > 1) repeat_buyers")
                .getSingleResult());
    }

    /** Daily order counts: [String yyyy-MM-dd, Long orders, Long distinct customers]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> dailyAnalytics(Instant from, Instant to) {
        return getEntityManager().createNativeQuery(
                        "SELECT TO_CHAR(placed_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS day, COUNT(*) AS orders, "
                                + "COUNT(DISTINCT user_id) AS customers FROM orders "
                                + "WHERE deleted_at IS NULL AND placed_at >= :from AND placed_at < :to "
                                + "GROUP BY 1 ORDER BY 1")
                .setParameter("from", from).setParameter("to", to).getResultList();
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    public long countByUser(Long userId) {
        return count("user.id = ?1 and deletedAt is null", userId);
    }

    public BigDecimal sumPaidByUser(Long userId) {
        BigDecimal result = getEntityManager().createQuery(
                        "select coalesce(sum(o.grandTotal), 0) from Order o where o.user.id = :userId and o.deletedAt is null "
                                + "and o.status <> :cancelled and o.paymentStatus in (:paid, :partial)", BigDecimal.class)
                .setParameter("userId", userId)
                .setParameter("cancelled", OrderStatus.CANCELLED)
                .setParameter("paid", PaymentStatus.PAID)
                .setParameter("partial", PaymentStatus.PARTIALLY_REFUNDED)
                .getSingleResult();
        return result == null ? BigDecimal.ZERO : result;
    }

    public List<Order> findByUserRecent(Long userId, int limit) {
        return find("select o from Order o where o.user.id = ?1 and o.deletedAt is null order by o.placedAt desc, o.id desc", userId)
                .page(Page.ofSize(limit)).list();
    }

    public long countByUserAndStatusNot(Long userId, List<OrderStatus> excluded) {
        return find("user.id = ?1 and status not in ?2 and deletedAt is null", userId, excluded).count();
    }
}
