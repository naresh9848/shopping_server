package com.ecommerce.security;

import com.ecommerce.entity.User;
import com.ecommerce.enums.RoleName;
import com.ecommerce.exception.ApiException;
import com.ecommerce.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.Optional;
import java.util.Set;

/** Resolves the authenticated user for the current request from the validated JWT. */
@ApplicationScoped
public class CurrentUser {

    @Inject
    JsonWebToken jwt;

    @Inject
    UserRepository userRepository;

    public Optional<Long> id() {
        try {
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(Long.parseLong(subject));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public Long idOrNull() {
        return id().orElse(null);
    }

    public Optional<User> user() {
        return id().flatMap(userRepository::findActiveById);
    }

    public User requireUser() {
        User user = user().orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
        if (user.status != com.ecommerce.enums.UserStatus.ACTIVE) {
            throw ApiException.forbidden("ACCOUNT_DISABLED", "Your account is not active. Please contact support.");
        }
        return user;
    }

    public Set<String> groups() {
        try {
            Set<String> groups = jwt.getGroups();
            return groups == null ? Set.of() : groups;
        } catch (Exception e) {
            return Set.of();
        }
    }

    public boolean hasRole(RoleName role) {
        return groups().contains(role.name());
    }

    public boolean hasAnyRole(RoleName... roles) {
        Set<String> groups = groups();
        for (RoleName role : roles) {
            if (groups.contains(role.name())) {
                return true;
            }
        }
        return false;
    }

    public boolean isAuthenticated() {
        return id().isPresent();
    }
}
