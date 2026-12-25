package com.ecommerce.repository;

import com.ecommerce.entity.AuditLog;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AuditLogRepository implements PanacheRepository<AuditLog> {

    public PanacheQuery<AuditLog> recent(String action) {
        if (action != null && !action.isBlank()) {
            return find("lower(action) like ?1 order by createdAt desc", "%" + action.trim().toLowerCase() + "%");
        }
        return find("order by createdAt desc");
    }
}
