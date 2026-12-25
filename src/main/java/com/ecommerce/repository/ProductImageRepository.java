package com.ecommerce.repository;

import com.ecommerce.entity.ProductImage;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ProductImageRepository implements PanacheRepository<ProductImage> {

    public List<ProductImage> findByProduct(Long productId) {
        return find("product.id = ?1 order by sortOrder asc, id asc", productId).list();
    }

    public Optional<ProductImage> findByIdAndProduct(Long id, Long productId) {
        return find("id = ?1 and product.id = ?2", id, productId).firstResultOptional();
    }
}
