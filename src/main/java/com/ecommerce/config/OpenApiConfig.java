package com.ecommerce.config;

import org.eclipse.microprofile.openapi.annotations.Components;
import org.eclipse.microprofile.openapi.annotations.OpenAPIDefinition;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeType;
import org.eclipse.microprofile.openapi.annotations.info.Contact;
import org.eclipse.microprofile.openapi.annotations.info.Info;
import org.eclipse.microprofile.openapi.annotations.info.License;
import org.eclipse.microprofile.openapi.annotations.security.SecurityScheme;

@OpenAPIDefinition(
        info = @Info(
                title = "VV Boutique E-commerce API",
                version = "1.0.0",
                description = "REST API for authentication, catalog, cart, wishlist, checkout, payments, orders, inventory, reviews, notifications and administration. "
                        + "Authenticate with `POST /api/v1/auth/login` and send the access token as `Authorization: Bearer <token>`.",
                contact = @Contact(name = "VV Boutique Engineering", email = "support@vvboutique.local"),
                license = @License(name = "Proprietary")),
        components = @Components(
                securitySchemes = @SecurityScheme(
                        securitySchemeName = "bearerAuth",
                        type = SecuritySchemeType.HTTP,
                        scheme = "bearer",
                        bearerFormat = "JWT",
                        description = "JWT access token issued by /api/v1/auth/login or /api/v1/auth/refresh")))
public final class OpenApiConfig {
    private OpenApiConfig() {
    }
}
