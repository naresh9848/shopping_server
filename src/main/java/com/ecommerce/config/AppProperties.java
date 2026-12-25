package com.ecommerce.config;

import io.smallrye.config.ConfigMapping;

import java.util.Optional;

/** Typed application configuration (prefix {@code app}). Values are overridable via environment variables. */
@ConfigMapping(prefix = "app")
public interface AppProperties {

    String frontendUrl();

    String uploadDir();

    boolean seedDemoData();

    Admin admin();

    Order order();

    Security security();

    Razorpay razorpay();

    Cloudinary cloudinary();

    interface Admin {
        String email();
        String password();
        String fullName();
    }

    interface Order {
        int paymentTimeoutMinutes();
        int returnWindowDays();
    }

    interface Security {
        int authRateLimitPerMinute();
        int loginRateLimitPerMinute();
        int maxFailedLogins();
        int lockoutMinutes();
        long accessTokenTtlSeconds();
        int refreshTokenTtlDays();
        int resetTokenTtlMinutes();
        int verificationTokenTtlHours();
    }

    interface Razorpay {
        Optional<String> keyId();
        Optional<String> keySecret();
        Optional<String> webhookSecret();
        boolean mockEnabled();
        String mockSecret();
        String currency();
        String apiBaseUrl();
    }

    interface Cloudinary {
        Optional<String> cloudName();
        Optional<String> apiKey();
        Optional<String> apiSecret();
        String folder();
    }
}
