package com.ecommerce.repository;

import com.ecommerce.entity.Coupon;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@ApplicationScoped
public class CouponRepository implements PanacheRepository<Coupon> {

    public Optional<Coupon> findByCode(String code) {
        return find("upper(code) = ?1 and deletedAt is null", code.trim().toUpperCase()).firstResultOptional();
    }

    public Optional<Coupon> findByCodeForUpdate(String code) {
        return find("upper(code) = ?1 and deletedAt is null", code.trim().toUpperCase())
                .withLock(LockModeType.PESSIMISTIC_WRITE).firstResultOptional();
    }

    public Optional<Coupon> findByIdNotDeleted(Long id) {
        return find("id = ?1 and deletedAt is null", id).firstResultOptional();
    }

    public io.quarkus.hibernate.orm.panache.PanacheQuery<Coupon> search(String q, Boolean active) {
        StringBuilder hql = new StringBuilder("deletedAt is null");
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        if (active != null) {
            hql.append(" and active = :active");
            params.put("active", active);
        }
        if (q != null && !q.isBlank()) {
            hql.append(" and (lower(code) like :q or lower(description) like :q)");
            params.put("q", "%" + q.trim().toLowerCase() + "%");
        }
        hql.append(" order by createdAt desc, id desc");
        return find(hql.toString(), params);
    }

    /** Checks uniqueness across soft-deleted rows too (the DB unique constraint includes them). */
    public boolean existsByCode(String code, Long excludeId) {
        String upper = code.trim().toUpperCase();
        if (excludeId == null) {
            return count("upper(code) = ?1", upper) > 0;
        }
        return count("upper(code) = ?1 and id <> ?2", upper, excludeId) > 0;
    }
}
