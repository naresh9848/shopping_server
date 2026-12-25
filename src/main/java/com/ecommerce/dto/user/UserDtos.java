package com.ecommerce.dto.user;

import com.ecommerce.util.PasswordRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class UserDtos {

    private UserDtos() {
    }

    public record UserResponse(
            Long id,
            String fullName,
            String email,
            String phone,
            String profileImageUrl,
            boolean emailVerified,
            boolean phoneVerified,
            String status,
            List<String> roles,
            boolean notifyOrderUpdates,
            boolean notifyPromotions,
            boolean notifyEmail,
            Instant createdAt) {
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @NotBlank(message = "Mobile number is required")
            @Pattern(regexp = PasswordRules.PHONE_REGEX, message = PasswordRules.PHONE_MESSAGE)
            String phone) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required")
            String currentPassword,

            @NotBlank(message = "New password is required")
            @Pattern(regexp = PasswordRules.PASSWORD_REGEX, message = PasswordRules.PASSWORD_MESSAGE)
            String newPassword,

            @NotBlank(message = "Please confirm your new password")
            String confirmPassword) {
    }

    public record NotificationPreferencesRequest(
            boolean orderUpdates,
            boolean promotions,
            boolean email) {
    }

    public record NotificationResponse(
            Long id,
            String type,
            String title,
            String message,
            String link,
            Instant readAt,
            Instant createdAt) {
    }

    public record UnreadCountResponse(long unread) {
    }

    public record AdminUpdateUserRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120)
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email) {
    }
}
