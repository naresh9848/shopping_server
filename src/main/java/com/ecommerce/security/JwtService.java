package com.ecommerce.security;

import com.ecommerce.config.AppProperties;
import com.ecommerce.entity.User;
import io.smallrye.jwt.build.Jwt;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Issues RS256-signed JWT access tokens. Signing/verification keys come from configuration. */
@ApplicationScoped
public class JwtService {

    public static final String ISSUER = "https://shopsphere.local";
    public static final String CLAIM_TOKEN_VERSION = "ver";
    public static final String CLAIM_FULL_NAME = "name";

    @Inject
    AppProperties properties;

    public IssuedAccessToken issueAccessToken(User user) {
        Instant now = Instant.now();
        long ttl = properties.security().accessTokenTtlSeconds();
        Set<String> groups = user.roles.stream().map(r -> r.name.name()).collect(Collectors.toSet());
        String token = Jwt.claims()
                .issuer(ISSUER)
                .subject(String.valueOf(user.id))
                .upn(user.email)
                .groups(groups)
                .claim(CLAIM_FULL_NAME, user.fullName)
                .claim(CLAIM_TOKEN_VERSION, user.tokenVersion)
                .claim("jti", UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ttl))
                .sign();
        return new IssuedAccessToken(token, ttl);
    }

    public record IssuedAccessToken(String token, long expiresInSeconds) {
    }
}
