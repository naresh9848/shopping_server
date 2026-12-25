package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.repository.RoleRepository;
import com.ecommerce.repository.UserRepository;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;

import java.util.ArrayList;

/** Ensures the configured bootstrap administrator exists on application startup. */
@ApplicationScoped
public class AdminBootstrap {

    private static final Logger LOG = Logger.getLogger(AdminBootstrap.class);

    @Inject
    AppProperties properties;

    @Inject
    UserRepository userRepository;

    @Inject
    RoleRepository roleRepository;

    @Transactional
    void onStart(@Observes StartupEvent event) {
        String email = properties.admin().email() == null ? "" : properties.admin().email().trim().toLowerCase();
        if (email.isBlank()) {
            return;
        }
        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseThrow(() -> new IllegalStateException("ADMIN role missing - check Flyway migrations"));
        User existing = userRepository.findByEmail(email).orElse(null);
        if (existing == null) {
            User admin = new User();
            admin.fullName = properties.admin().fullName() == null || properties.admin().fullName().isBlank()
                    ? "Store Administrator" : properties.admin().fullName().trim();
            admin.email = email;
            admin.phone = "9000000000";
            admin.passwordHash = BcryptUtil.bcryptHash(properties.admin().password());
            admin.emailVerified = true;
            admin.status = UserStatus.ACTIVE;
            admin.roles = new ArrayList<>();
            admin.roles.add(adminRole);
            userRepository.persist(admin);
            LOG.infof("Bootstrap administrator created: %s", email);
        } else if (existing.roles.stream().noneMatch(r -> r.name == RoleName.ADMIN)) {
            existing.roles.add(adminRole);
            LOG.infof("Existing user %s granted ADMIN role", email);
        }
    }
}
