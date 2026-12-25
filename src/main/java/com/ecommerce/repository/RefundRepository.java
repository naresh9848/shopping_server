package com.ecommerce.repository;

import com.ecommerce.entity.Refund;
import com.ecommerce.enums.RefundStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class RefundRepository implements PanacheRepository<Refund> {

    public Optional<Refund> findByIdempotencyKey(String idempotencyKey) {
        return find("idempotencyKey", idempotencyKey).firstResultOptional();
    }

    public Optional<Refund> findByIdForUpdate(Long id) {
        return find("id = ?1", id).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public List<Refund> findByOrderId(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).list();
    }

    public Optional<Refund> findByReturnId(Long returnId) {
        return find("returnRequest.id = ?1 order by id desc", returnId).firstResultOptional();
    }

    public PanacheQuery<Refund> search(RefundStatus status) {
        if (status != null) {
            return find("select r from Refund r join fetch r.order o join fetch o.user where r.status = ?1 order by r.createdAt desc, r.id desc", status);
        }
        return find("select r from Refund r join fetch r.order o join fetch o.user order by r.createdAt desc, r.id desc");
    }

    public BigDecimal sumCompletedBetween(Instant from, Instant to) {
        BigDecimal result = getEntityManager().createQuery(
                        "select coalesce(sum(r.amount), 0) from Refund r where r.status = :status "
                                + "and r.processedAt >= :from and r.processedAt < :to", BigDecimal.class)
                .setParameter("status", RefundStatus.COMPLETED)
                .setParameter("from", from).setParameter("to", to)
                .getSingleResult();
        return result == null ? BigDecimal.ZERO : result;
    }

    public BigDecimal sumCompleted() {
        BigDecimal result = getEntityManager().createQuery(
                "select coalesce(sum(r.amount), 0) from Refund r where r.status = :status", BigDecimal.class)
                .setParameter("status", RefundStatus.COMPLETED).getSingleResult();
        return result == null ? BigDecimal.ZERO : result;
    }
}
