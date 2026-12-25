package com.ecommerce.repository;

import com.ecommerce.entity.ReturnRequest;
import com.ecommerce.enums.ReturnStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ReturnRequestRepository implements PanacheRepository<ReturnRequest> {

    private static final List<ReturnStatus> OPEN_STATUSES = List.of(
            ReturnStatus.REQUESTED, ReturnStatus.APPROVED, ReturnStatus.RECEIVED, ReturnStatus.REFUND_INITIATED);

    public List<ReturnRequest> findByOrderId(Long orderId) {
        return find("order.id = ?1 order by id desc", orderId).list();
    }

    public Optional<ReturnRequest> findOpenByOrderId(Long orderId) {
        return find("order.id = ?1 and status in ?2", orderId, OPEN_STATUSES).firstResultOptional();
    }

    public Optional<ReturnRequest> findByIdForUpdate(Long id) {
        return find("id = ?1", id).withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public PanacheQuery<ReturnRequest> findByUser(Long userId, ReturnStatus status) {
        if (status != null) {
            return find("select r from ReturnRequest r join fetch r.order o where r.user.id = ?1 and r.status = ?2 order by r.createdAt desc, r.id desc", userId, status);
        }
        return find("select r from ReturnRequest r join fetch r.order o where r.user.id = ?1 order by r.createdAt desc, r.id desc", userId);
    }

    public PanacheQuery<ReturnRequest> search(ReturnStatus status, String q) {
        StringBuilder filter = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (status != null) {
            filter.append(" and r.status = :status");
            params.put("status", status);
        }
        if (q != null && !q.isBlank()) {
            filter.append(" and (lower(r.returnNumber) like :q or lower(o.orderNumber) like :q or lower(u.email) like :q)");
            params.put("q", "%" + q.trim().toLowerCase() + "%");
        }
        String base = " from ReturnRequest r join r.order o join r.user u";
        String hql = "select r" + base + filter + " order by r.createdAt desc, r.id desc";
        return find(hql, params);
    }

    public long countByStatus(ReturnStatus status) {
        return count("status", status);
    }
}
