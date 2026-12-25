package com.ecommerce.service;

import com.ecommerce.dto.user.UserDtos.ChangePasswordRequest;
import com.ecommerce.dto.user.UserDtos.NotificationPreferencesRequest;
import com.ecommerce.dto.user.UserDtos.UpdateProfileRequest;
import com.ecommerce.dto.user.UserDtos.UserResponse;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.RefreshTokenRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.CurrentUser;
import io.quarkus.elytron.security.common.BcryptUtil;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;

@ApplicationScoped
public class UserService {

    @Inject
    CurrentUser currentUser;

    @Inject
    UserRepository userRepository;

    @Inject
    RefreshTokenRepository refreshTokenRepository;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    @Transactional
    public UserResponse me() {
        return UserMapper.toUserResponse(currentUser.requireUser());
    }

    @Transactional
    public UserResponse updateProfile(UpdateProfileRequest request) {
        User user = currentUser.requireUser();
        String phone = request.phone().trim();
        long duplicatePhone = userRepository.count("phone = ?1 and id <> ?2 and deletedAt is null", phone, user.id);
        if (duplicatePhone > 0) {
            throw ApiException.conflict("PHONE_IN_USE", "This mobile number is already linked to another account");
        }
        user.fullName = request.fullName().trim();
        user.phone = phone;
        auditService.log(user.id, "PROFILE_UPDATED", "User", String.valueOf(user.id), "Profile updated");
        return UserMapper.toUserResponse(user);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        User user = currentUser.requireUser();
        if (!BcryptUtil.matches(request.currentPassword(), user.passwordHash)) {
            throw ApiException.badRequest("INVALID_CURRENT_PASSWORD", "Your current password is incorrect");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw ApiException.badRequest("PASSWORD_MISMATCH", "New password and confirmation do not match");
        }
        if (BcryptUtil.matches(request.newPassword(), user.passwordHash)) {
            throw ApiException.badRequest("SAME_PASSWORD", "New password must be different from your current password");
        }
        user.passwordHash = BcryptUtil.bcryptHash(request.newPassword(), 10);
        user.tokenVersion++;
        refreshTokenRepository.revokeAllForUser(user.id, Instant.now());
        auditService.log(user.id, "PASSWORD_CHANGED", "User", String.valueOf(user.id), "Password changed by user");
        emailService.sendPasswordChangedEmail(user);
    }

    @Transactional
    public UserResponse updateNotificationPreferences(NotificationPreferencesRequest request) {
        User user = currentUser.requireUser();
        user.notifyOrderUpdates = request.orderUpdates();
        user.notifyPromotions = request.promotions();
        user.notifyEmail = request.email();
        return UserMapper.toUserResponse(user);
    }

    @Transactional
    public UserResponse updateAvatar(String imageUrl) {
        User user = currentUser.requireUser();
        user.profileImageUrl = imageUrl;
        return UserMapper.toUserResponse(user);
    }
}
