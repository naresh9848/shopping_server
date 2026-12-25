package com.ecommerce.repository;

import com.ecommerce.entity.Payment;
import com.ecommerce.enums.TransactionStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class PaymentRepository implements PanacheRepository<Payment> {

    public List<Payment> findByOrderId(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).list();
    }

    public Optional<Payment> findByIdForUpdate(Long id) {
        return find("id = ?1", id).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Payment> findByGatewayOrderId(String gatewayOrderId) {
        return find("gatewayOrderId = ?1", gatewayOrderId).firstResultOptional();
    }

    public Optional<Payment> findByGatewayOrderIdForUpdate(String gatewayOrderId) {
        return find("gatewayOrderId = ?1", gatewayOrderId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Payment> findLatestByOrderId(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).firstResultOptional();
    }

    public Optional<Payment> findLatestByOrderIdForUpdate(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public PanacheQuery<Payment> findByUser(Long userId) {
        return find("user.id = ?1 order by createdAt desc, id desc", userId);
    }

    public List<Payment> findPaidByOrderId(Long orderId) {
        return find("order.id = ?1 and status in (?2, ?3) order by id desc", orderId,
                TransactionStatus.SUCCESS, TransactionStatus.PARTIALLY_REFUNDED).list();
    }

    public List<Payment> findPaidByOrderIdForUpdate(Long orderId) {
        return find("order.id = ?1 and status in (?2, ?3) order by id desc", orderId,
                TransactionStatus.SUCCESS, TransactionStatus.PARTIALLY_REFUNDED)
                .withLock(LockModeType.PESSIMISTIC_WRITE).list();
    }
}
