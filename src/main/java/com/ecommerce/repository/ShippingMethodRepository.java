package com.ecommerce.repository;

import com.ecommerce.entity.ShippingMethod;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ShippingMethodRepository implements PanacheRepository<ShippingMethod> {

    public List<ShippingMethod> findActive() {
        return find("active = true order by sortOrder asc, id asc").list();
    }

    public List<ShippingMethod> findAllOrdered() {
        return find("order by sortOrder asc, id asc").list();
    }

    public Optional<ShippingMethod> findByCode(String code) {
        return find("upper(code) = ?1", code.trim().toUpperCase()).firstResultOptional();
    }

    public boolean existsByCode(String code, Long excludeId) {
        String upper = code.trim().toUpperCase();
        if (excludeId == null) {
            return count("upper(code) = ?1", upper) > 0;
        }
        return count("upper(code) = ?1 and id <> ?2", upper, excludeId) > 0;
    }
}
