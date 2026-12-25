# syntax=docker/dockerfile:1
# =====================================================================
# ShopSphere backend — multi-stage build
#   Build stage:   Maven 3.9 + Eclipse Temurin 21 (compiles the Quarkus fast-jar)
#   Runtime stage: Eclipse Temurin 21 JRE on Alpine (non-root, health-checked)
# =====================================================================

# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml ./
COPY src ./src
RUN mvn -B -ntp -DskipTests package

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre-alpine

# curl -> container healthcheck, openssl -> RSA keypair generation, su-exec -> drop privileges
RUN apk add --no-cache curl openssl su-exec \
    && addgroup -S -g 10001 shopsphere \
    && adduser -S -D -u 10001 -G shopsphere -h /deploy shopsphere \
    && mkdir -p /deploy/app /deploy/keys /deploy/uploads \
    && chown -R shopsphere:shopsphere /deploy

WORKDIR /deploy/app

# Quarkus fast-jar layout
COPY --from=build /build/target/quarkus-app/lib/ ./lib/
COPY --from=build /build/target/quarkus-app/*.jar ./
COPY --from=build /build/target/quarkus-app/app/ ./app/
COPY --from=build /build/target/quarkus-app/quarkus/ ./quarkus/

COPY docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN chmod +x /usr/local/bin/docker-entrypoint.sh

# Production profile is the default for a packaged Quarkus jar.
# JWT key locations point to the shared /deploy/keys volume; the entrypoint
# generates an RSA-2048 key pair there on first start if none exists.
ENV QUARKUS_PROFILE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError" \
    APP_UPLOAD_DIR=/deploy/uploads \
    JWT_PRIVATE_KEY_LOCATION=file:/deploy/keys/private.pem \
    JWT_PUBLIC_KEY_LOCATION=file:/deploy/keys/public.pem

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD curl -fsS http://127.0.0.1:8080/q/health || exit 1

ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
