package com.ecommerce.repository;

import com.ecommerce.entity.Category;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class CategoryRepository implements PanacheRepository<Category> {

    public List<Category> findActive() {
        return find("deletedAt is null and enabled = true order by sortOrder asc, name asc").list();
    }

    public List<Category> findAllNotDeleted() {
        return find("deletedAt is null order by sortOrder asc, name asc").list();
    }

    public Optional<Category> findBySlug(String slug) {
        return find("slug = ?1 and deletedAt is null", slug).firstResultOptional();
    }

    public Optional<Category> findByIdNotDeleted(Long id) {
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

    public List<Category> findByParentId(Long parentId) {
        return find("parent.id = ?1 and deletedAt is null", parentId).list();
    }

    public long countProducts(Long categoryId) {
        return find("select p from Product p where p.category.id = ?1 and p.deletedAt is null", categoryId).count();
    }

    public boolean hasChildren(Long categoryId) {
        return count("parent.id = ?1 and deletedAt is null", categoryId) > 0;
    }
}
