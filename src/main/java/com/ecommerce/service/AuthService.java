package com.ecommerce.service;

import com.ecommerce.config.AppProperties;
import com.ecommerce.dto.auth.AuthDtos.AuthResponse;
import com.ecommerce.dto.auth.AuthDtos.ForgotPasswordRequest;
import com.ecommerce.dto.auth.AuthDtos.LoginRequest;
import com.ecommerce.dto.auth.AuthDtos.LogoutRequest;
import com.ecommerce.dto.auth.AuthDtos.RegisterRequest;
import com.ecommerce.dto.auth.AuthDtos.ResetPasswordRequest;
import com.ecommerce.dto.auth.AuthDtos.VerifyEmailRequest;
import com.ecommerce.entity.EmailVerificationToken;
import com.ecommerce.entity.PasswordResetToken;
import com.ecommerce.entity.RefreshToken;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.enums.NotificationType;
import com.ecommerce.enums.RoleName;
import com.ecommerce.enums.UserStatus;
import com.ecommerce.exception.ApiException;
import com.ecommerce.exception.AuthFailureException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.EmailVerificationTokenRepository;
import com.ecommerce.repository.PasswordResetTokenRepository;
import com.ecommerce.repository.RefreshTokenRepository;
import com.ecommerce.repository.RoleRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.CurrentUser;
import com.ecommerce.security.JwtService;
import com.ecommerce.util.Hashing;
import io.quarkus.elytron.security.common.BcryptUtil;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@ApplicationScoped
public class AuthService {

    private static final String DUMMY_HASH = BcryptUtil.bcryptHash("timing-protection-dummy-password", 10);

    @Inject
    UserRepository userRepository;

    @Inject
    RoleRepository roleRepository;

    @Inject
    RefreshTokenRepository refreshTokenRepository;

    @Inject
    PasswordResetTokenRepository passwordResetTokenRepository;

    @Inject
    EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Inject
    JwtService jwtService;

    @Inject
    AppProperties properties;

    @Inject
    EmailService emailService;

    @Inject
    AuditService auditService;

    @Inject
    NotificationService notificationService;

    @Inject
    CurrentUser currentUser;

    @Transactional
    public AuthResponse register(RegisterRequest request, String ip, String userAgent) {
        String email = normalizeEmail(request.email());
        if (!request.password().equals(request.confirmPassword())) {
            throw ApiException.badRequest("PASSWORD_MISMATCH", "Password and confirmation do not match");
        }
        if (userRepository.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_IN_USE", "An account with this email already exists");
        }
        if (userRepository.existsByPhone(request.phone().trim())) {
            throw ApiException.conflict("PHONE_IN_USE", "An account with this mobile number already exists");
        }
        Role customerRole = roleRepository.findByName(RoleName.CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("CUSTOMER role missing - check Flyway migrations"));

        User user = new User();
        user.fullName = request.fullName().trim();
        user.email = email;
        user.phone = request.phone().trim();
        user.passwordHash = BcryptUtil.bcryptHash(request.password(), 10);
        user.status = UserStatus.ACTIVE;
        user.roles.add(customerRole);
        userRepository.persist(user);

        createVerificationTokenAndSend(user);
        auditService.log(user.id, "REGISTER", "User", String.valueOf(user.id), "Customer registration: " + email);
        notificationService.notify(user, NotificationType.ACCOUNT, "Welcome to VV Boutique!",
                "Your account is ready. Verify your email address to keep your account secure.", "/profile");
        return issueTokens(user, ip, userAgent, null);
    }

    @Transactional(dontRollbackOn = AuthFailureException.class)
    public AuthResponse login(LoginRequest request, String ip, String userAgent) {
        String email = normalizeEmail(request.email());
        Instant now = Instant.now();
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            BcryptUtil.matches(request.password(), DUMMY_HASH);
            throw new AuthFailureException(401, "INVALID_CREDENTIALS", "Invalid email or password");
        }
        if (user.lockedUntil != null && user.lockedUntil.isAfter(now)) {
            long minutes = Math.max(1, Duration.between(now, user.lockedUntil).toMinutes() + 1);
            throw new AuthFailureException(423, "ACCOUNT_LOCKED",
                    "Too many failed login attempts. Your account is temporarily locked. Try again in " + minutes + " minute(s).");
        }
        if (!BcryptUtil.matches(request.password(), user.passwordHash)) {
            user.failedLoginAttempts++;
            int max = properties.security().maxFailedLogins();
            String message = "Invalid email or password";
            if (user.failedLoginAttempts >= max) {
                user.lockedUntil = now.plus(Duration.ofMinutes(properties.security().lockoutMinutes()));
                user.failedLoginAttempts = 0;
                message = "Too many failed login attempts. Your account is locked for " + properties.security().lockoutMinutes() + " minute(s).";
                auditService.log(user.id, "ACCOUNT_LOCKED", "User", String.valueOf(user.id), "Locked after repeated failed logins");
            }
            auditService.log(user.id, "LOGIN_FAILED", "User", String.valueOf(user.id), "Invalid password");
            throw new AuthFailureException(401, "INVALID_CREDENTIALS", message);
        }
        if (user.status != UserStatus.ACTIVE) {
            auditService.log(user.id, "LOGIN_BLOCKED", "User", String.valueOf(user.id), "Account status " + user.status);
            throw new AuthFailureException(403, "ACCOUNT_DISABLED", "Your account is not active. Please contact support.");
        }
        if (user.lockedUntil != null) {
            user.lockedUntil = null;
        }
        user.failedLoginAttempts = 0;
        user.lastLoginAt = now;
        auditService.log(user.id, "LOGIN", "User", String.valueOf(user.id), "Successful login");
        return issueTokens(user, ip, userAgent, null);
    }

    @Transactional(dontRollbackOn = AuthFailureException.class)
    public AuthResponse refresh(String rawRefreshToken, String ip, String userAgent) {
        String tokenHash = Hashing.sha256Hex(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHashForUpdate(tokenHash).orElse(null);
        if (stored == null) {
            throw new AuthFailureException(401, "INVALID_REFRESH_TOKEN", "Invalid refresh token");
        }
        Instant now = Instant.now();
        if (stored.revokedAt != null || stored.replacedByHash != null) {
            // Token reuse detected: revoke the entire token family.
            refreshTokenRepository.revokeFamily(stored.familyId, now);
            auditService.log(stored.user.id, "REFRESH_TOKEN_REUSE", "User", String.valueOf(stored.user.id),
                    "Revoked refresh token family " + stored.familyId);
            throw new AuthFailureException(401, "REFRESH_TOKEN_REUSED", "Your session is no longer valid. Please sign in again.");
        }
        if (stored.expiresAt.isBefore(now)) {
            stored.revokedAt = now;
            throw new AuthFailureException(401, "REFRESH_TOKEN_EXPIRED", "Your session has expired. Please sign in again.");
        }
        User user = userRepository.findActiveById(stored.user.id).orElse(null);
        if (user == null || user.status != UserStatus.ACTIVE) {
            refreshTokenRepository.revokeAllForUser(stored.user.id, now);
            throw new AuthFailureException(401, "ACCOUNT_UNAVAILABLE", "Your account is not active. Please contact support.");
        }

        String newRaw = Hashing.secureToken(48);
        String newHash = Hashing.sha256Hex(newRaw);
        stored.revokedAt = now;
        stored.replacedByHash = newHash;

        RefreshToken next = new RefreshToken();
        next.user = user;
        next.tokenHash = newHash;
        next.familyId = stored.familyId;
        next.expiresAt = now.plus(properties.security().refreshTokenTtlDays(), ChronoUnit.DAYS);
        next.ipAddress = truncate(ip, 64);
        next.userAgent = truncate(userAgent, 255);
        refreshTokenRepository.persist(next);

        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(user);
        return new AuthResponse(access.token(), newRaw, "Bearer", access.expiresInSeconds(), UserMapper.toUserResponse(user));
    }

    @Transactional
    public void logout(LogoutRequest request) {
        User user = currentUser.requireUser();
        Instant now = Instant.now();
        if (request != null && request.logoutAll()) {
            refreshTokenRepository.revokeAllForUser(user.id, now);
            user.tokenVersion++;
            auditService.log(user.id, "LOGOUT_ALL", "User", String.valueOf(user.id), "All sessions revoked");
            return;
        }
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            refreshTokenRepository.findByTokenHash(Hashing.sha256Hex(request.refreshToken()))
                    .filter(token -> token.user.id.equals(user.id))
                    .ifPresent(token -> {
                        if (token.revokedAt == null) {
                            token.revokedAt = now;
                        }
                    });
        }
        auditService.log(user.id, "LOGOUT", "User", String.valueOf(user.id), "Session revoked");
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null || user.status != UserStatus.ACTIVE) {
            // Always return the same response to avoid account enumeration.
            return;
        }
        Instant now = Instant.now();
        passwordResetTokenRepository.invalidateUnusedForUser(user.id, now);
        String raw = Hashing.secureToken(32);
        PasswordResetToken token = new PasswordResetToken();
        token.user = user;
        token.tokenHash = Hashing.sha256Hex(raw);
        token.expiresAt = now.plus(properties.security().resetTokenTtlMinutes(), ChronoUnit.MINUTES);
        passwordResetTokenRepository.persist(token);
        emailService.sendPasswordResetEmail(user, raw);
        auditService.log(user.id, "PASSWORD_RESET_REQUESTED", "User", String.valueOf(user.id), "Reset email requested");
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw ApiException.badRequest("PASSWORD_MISMATCH", "New password and confirmation do not match");
        }
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHash(Hashing.sha256Hex(request.token()))
                .orElseThrow(() -> ApiException.badRequest("INVALID_RESET_TOKEN", "This reset link is invalid or has already been used"));
        Instant now = Instant.now();
        if (token.usedAt != null || token.expiresAt.isBefore(now)) {
            throw ApiException.badRequest("RESET_TOKEN_EXPIRED", "This reset link has expired. Please request a new one.");
        }
        User user = userRepository.findActiveById(token.user.id)
                .orElseThrow(() -> ApiException.badRequest("INVALID_RESET_TOKEN", "This reset link is invalid"));
        if (user.status != UserStatus.ACTIVE) {
            throw ApiException.forbidden("ACCOUNT_DISABLED", "Your account is not active. Please contact support.");
        }
        token.usedAt = now;
        passwordResetTokenRepository.invalidateUnusedForUser(user.id, now);
        user.passwordHash = BcryptUtil.bcryptHash(request.newPassword(), 10);
        user.tokenVersion++;
        user.failedLoginAttempts = 0;
        user.lockedUntil = null;
        refreshTokenRepository.revokeAllForUser(user.id, now);
        auditService.log(user.id, "PASSWORD_RESET", "User", String.valueOf(user.id), "Password reset via email token");
        emailService.sendPasswordChangedEmail(user);
    }

    @Transactional
    public void verifyEmail(VerifyEmailRequest request) {
        EmailVerificationToken token = emailVerificationTokenRepository.findByTokenHash(Hashing.sha256Hex(request.token()))
                .orElseThrow(() -> ApiException.badRequest("INVALID_VERIFICATION_TOKEN", "This verification link is invalid"));
        User user = userRepository.findActiveById(token.user.id)
                .orElseThrow(() -> ApiException.badRequest("INVALID_VERIFICATION_TOKEN", "This verification link is invalid"));
        if (token.usedAt != null) {
            if (user.emailVerified) {
                return;
            }
            throw ApiException.badRequest("VERIFICATION_TOKEN_USED", "This verification link has already been used. Request a new one.");
        }
        if (token.expiresAt.isBefore(Instant.now())) {
            throw ApiException.badRequest("VERIFICATION_TOKEN_EXPIRED", "This verification link has expired. Request a new one.");
        }
        token.usedAt = Instant.now();
        user.emailVerified = true;
        auditService.log(user.id, "EMAIL_VERIFIED", "User", String.valueOf(user.id), "Email verified: " + user.email);
    }

    @Transactional
    public void resendVerification() {
        User user = currentUser.requireUser();
        if (user.emailVerified) {
            return;
        }
        createVerificationTokenAndSend(user);
    }

    private void createVerificationTokenAndSend(User user) {
        Instant now = Instant.now();
        emailVerificationTokenRepository.invalidateUnusedForUser(user.id, now);
        String raw = Hashing.secureToken(32);
        EmailVerificationToken token = new EmailVerificationToken();
        token.user = user;
        token.tokenHash = Hashing.sha256Hex(raw);
        token.expiresAt = now.plus(properties.security().verificationTokenTtlHours(), ChronoUnit.HOURS);
        emailVerificationTokenRepository.persist(token);
        emailService.sendVerificationEmail(user, raw);
    }

    private AuthResponse issueTokens(User user, String ip, String userAgent, String familyId) {
        Instant now = Instant.now();
        String rawRefresh = Hashing.secureToken(48);
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.user = user;
        refreshToken.tokenHash = Hashing.sha256Hex(rawRefresh);
        refreshToken.familyId = familyId != null ? familyId : UUID.randomUUID().toString();
        refreshToken.expiresAt = now.plus(properties.security().refreshTokenTtlDays(), ChronoUnit.DAYS);
        refreshToken.ipAddress = truncate(ip, 64);
        refreshToken.userAgent = truncate(userAgent, 255);
        refreshTokenRepository.persist(refreshToken);
        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(user);
        return new AuthResponse(access.token(), rawRefresh, "Bearer", access.expiresInSeconds(), UserMapper.toUserResponse(user));
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
