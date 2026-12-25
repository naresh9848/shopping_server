package com.ecommerce.repository;

import com.ecommerce.entity.Address;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class AddressRepository implements PanacheRepository<Address> {

    public List<Address> findByUser(Long userId) {
        return find("user.id = ?1 and deletedAt is null order by isDefault desc, id desc", userId).list();
    }

    public Optional<Address> findByIdAndUser(Long id, Long userId) {
        return find("id = ?1 and user.id = ?2 and deletedAt is null", id, userId).firstResultOptional();
    }

    public long countByUser(Long userId) {
        return count("user.id = ?1 and deletedAt is null", userId);
    }

    public int clearDefault(Long userId, Long exceptId) {
        return update("isDefault = false where user.id = ?1 and deletedAt is null and id <> ?2", userId, exceptId);
    }

    public Optional<Address> findDefault(Long userId) {
        return find("user.id = ?1 and isDefault = true and deletedAt is null", userId).firstResultOptional();
    }
}
