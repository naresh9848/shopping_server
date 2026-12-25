package com.ecommerce.repository;

import com.ecommerce.entity.User;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.UserStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class UserRepository implements PanacheRepository<User> {

    public Optional<User> findByEmail(String email) {
        return find("lower(email) = ?1 and deletedAt is null", email.toLowerCase()).firstResultOptional();
    }

    public Optional<User> findActiveById(Long id) {
        return find("id = ?1 and deletedAt is null", id).firstResultOptional();
    }

    public boolean existsByEmail(String email) {
        return count("lower(email) = ?1 and deletedAt is null", email.toLowerCase()) > 0;
    }

    public boolean existsByPhone(String phone) {
        return count("phone = ?1 and deletedAt is null", phone) > 0;
    }

    public PanacheQuery<User> search(String q, RoleName role, UserStatus status) {
        StringBuilder hql = new StringBuilder("select distinct u from User u left join u.roles r where u.deletedAt is null");
        Map<String, Object> params = new HashMap<>();
        if (role != null) {
            hql.append(" and r.name = :role");
            params.put("role", role);
        }
        if (status != null) {
            hql.append(" and u.status = :status");
            params.put("status", status);
        }
        if (q != null && !q.isBlank()) {
            hql.append(" and (lower(u.fullName) like :q or lower(u.email) like :q or u.phone like :q)");
            params.put("q", "%" + q.trim().toLowerCase() + "%");
        }
        hql.append(" order by u.createdAt desc");
        return find(hql.toString(), params);
    }

    public long countCustomers() {
        return find("select distinct u from User u join u.roles r where r.name = ?1 and u.deletedAt is null and u.status = ?2",
                RoleName.CUSTOMER, UserStatus.ACTIVE).count();
    }

    public long countAllActive() {
        return count("deletedAt is null and status = ?1", UserStatus.ACTIVE);
    }

    public List<User> findDeliveryPartners() {
        return find("select distinct u from User u join u.roles r where r.name = ?1 and u.deletedAt is null order by u.fullName",
                RoleName.DELIVERY_PARTNER).list();
    }

    public List<User> findAdminsAndManagers() {
        return find("select distinct u from User u join u.roles r where r.name in (?1, ?2) and u.deletedAt is null and u.status = ?3",
                RoleName.ADMIN, RoleName.MANAGER, UserStatus.ACTIVE).list();
    }

    public boolean existsByRole(RoleName role) {
        return find("select distinct u from User u join u.roles r where r.name = ?1 and u.deletedAt is null", role).count() > 0;
    }
}
