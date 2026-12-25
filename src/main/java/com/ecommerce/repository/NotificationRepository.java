package com.ecommerce.repository;

import com.ecommerce.entity.Notification;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class NotificationRepository implements PanacheRepository<Notification> {

    public PanacheQuery<Notification> findByUser(Long userId) {
        return find("user.id = ?1 order by createdAt desc, id desc", userId);
    }

    public long countUnread(Long userId) {
        return count("user.id = ?1 and readAt is null", userId);
    }

    public Optional<Notification> findByIdAndUser(Long id, Long userId) {
        return find("id = ?1 and user.id = ?2", id, userId).firstResultOptional();
    }

    public int markAllRead(Long userId, Instant now) {
        return update("readAt = ?1 where user.id = ?2 and readAt is null", now, userId);
    }
}
