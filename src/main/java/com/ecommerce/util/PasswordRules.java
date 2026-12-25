package com.ecommerce.util;

/** Shared password and contact validation rules (mirrored in the frontend Zod schemas). */
public final class PasswordRules {

    /** At least 8 chars, one upper, one lower, one digit, one special character, no whitespace. */
    public static final String PASSWORD_REGEX = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S{8,64}$";
    public static final String PASSWORD_MESSAGE =
            "Password must be 8-64 characters and include an uppercase letter, a lowercase letter, a digit and a special character";

    public static final String PHONE_REGEX = "^[6-9]\\d{9}$";
    public static final String PHONE_MESSAGE = "Enter a valid 10-digit Indian mobile number";

    public static final String POSTAL_CODE_REGEX = "^[1-9][0-9]{5}$";
    public static final String POSTAL_CODE_MESSAGE = "Enter a valid 6-digit PIN code";

    private PasswordRules() {
    }
}
