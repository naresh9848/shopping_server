package com.ecommerce.dto.auth;

import com.ecommerce.dto.user.UserDtos.UserResponse;
import com.ecommerce.util.PasswordRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 190, message = "Email is too long")
            String email,

            @NotBlank(message = "Mobile number is required")
            @Pattern(regexp = PasswordRules.PHONE_REGEX, message = PasswordRules.PHONE_MESSAGE)
            String phone,

            @NotBlank(message = "Password is required")
            @Pattern(regexp = PasswordRules.PASSWORD_REGEX, message = PasswordRules.PASSWORD_MESSAGE)
            String password,

            @NotBlank(message = "Please confirm your password")
            String confirmPassword) {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            String password) {
    }

    public record RefreshRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken) {
    }

    public record LogoutRequest(
            String refreshToken,
            boolean logoutAll) {
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required")
            String token,

            @NotBlank(message = "New password is required")
            @Pattern(regexp = PasswordRules.PASSWORD_REGEX, message = PasswordRules.PASSWORD_MESSAGE)
            String newPassword,

            @NotBlank(message = "Please confirm your new password")
            String confirmPassword) {
    }

    public record VerifyEmailRequest(
            @NotBlank(message = "Verification token is required")
            String token) {
    }

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresIn,
            UserResponse user) {
    }
}
