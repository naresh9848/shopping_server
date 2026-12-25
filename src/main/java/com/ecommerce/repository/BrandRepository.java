package com.ecommerce.repository;

import com.ecommerce.entity.Brand;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class BrandRepository implements PanacheRepository<Brand> {

    public List<Brand> findActive() {
        return find("deletedAt is null and enabled = true order by name asc").list();
    }

    public List<Brand> findAllNotDeleted() {
        return find("deletedAt is null order by name asc").list();
    }

    public Optional<Brand> findByIdNotDeleted(Long id) {
        return find("id = ?1 and deletedAt is null", id).firstResultOptional();
    }

    public boolean existsBySlug(String slug, Long excludeId) {
        if (excludeId == null) {
            return count("slug = ?1", slug) > 0;
        }
        return count("slug = ?1 and id <> ?2", slug, excludeId) > 0;
    }

    public boolean existsByName(String name, Long excludeId) {
        if (excludeId == null) {
            return count("lower(name) = ?1 and deletedAt is null", name.toLowerCase()) > 0;
        }
        return count("lower(name) = ?1 and deletedAt is null and id <> ?2", name.toLowerCase(), excludeId) > 0;
    }

    public long countProducts(Long brandId) {
        return find("select p from Product p where p.brand.id = ?1 and p.deletedAt is null", brandId).count();
    }
}
