package com.ecommerce.security;

/** Role name constants for use in {@code @RolesAllowed} annotations. */
public final class SecurityRoles {

    public static final String CUSTOMER = "CUSTOMER";
    public static final String ADMIN = "ADMIN";
    public static final String MANAGER = "MANAGER";
    public static final String DELIVERY_PARTNER = "DELIVERY_PARTNER";

    private SecurityRoles() {
    }
}
