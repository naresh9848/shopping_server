package com.ecommerce.repository;

import com.ecommerce.entity.EmailVerificationToken;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class EmailVerificationTokenRepository implements PanacheRepository<EmailVerificationToken> {

    public Optional<EmailVerificationToken> findByTokenHash(String tokenHash) {
        return find("tokenHash", tokenHash).firstResultOptional();
    }

    public int invalidateUnusedForUser(Long userId, Instant now) {
        return update("usedAt = ?1 where user.id = ?2 and usedAt is null", now, userId);
    }
}
