package com.ecommerce.repository;

import com.ecommerce.entity.Role;
import com.ecommerce.enums.RoleName;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class RoleRepository implements PanacheRepository<Role> {

    public Optional<Role> findByName(RoleName name) {
        return find("name", name).firstResultOptional();
    }
}
