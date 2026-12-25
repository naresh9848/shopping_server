package com.ecommerce.entity;

import com.ecommerce.enums.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "users")
public class User extends SoftDeleteEntity {

    @Column(name = "full_name", nullable = false, length = 120)
    public String fullName;

    @Column(name = "email", nullable = false, length = 190)
    public String email;

    @Column(name = "phone", nullable = false, length = 20)
    public String phone;

    @Column(name = "password_hash", nullable = false, length = 100)
    public String passwordHash;

    @Column(name = "profile_image_url", length = 1000)
    public String profileImageUrl;

    @Column(name = "email_verified", nullable = false)
    public boolean emailVerified;

    @Column(name = "phone_verified", nullable = false)
    public boolean phoneVerified;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    public UserStatus status = UserStatus.ACTIVE;

    @Column(name = "token_version", nullable = false)
    public int tokenVersion;

    @Column(name = "failed_login_attempts", nullable = false)
    public int failedLoginAttempts;

    @Column(name = "locked_until")
    public Instant lockedUntil;

    @Column(name = "last_login_at")
    public Instant lastLoginAt;

    @Column(name = "notify_order_updates", nullable = false)
    public boolean notifyOrderUpdates = true;

    @Column(name = "notify_promotions", nullable = false)
    public boolean notifyPromotions = true;

    @Column(name = "notify_email", nullable = false)
    public boolean notifyEmail = true;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    public List<Role> roles = new ArrayList<>();

    public boolean hasRole(com.ecommerce.enums.RoleName roleName) {
        return roles.stream().anyMatch(r -> r.name == roleName);
    }
}
