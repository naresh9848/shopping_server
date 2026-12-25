#!/bin/sh
# ShopSphere backend container entrypoint.
#   1. Ensures persistent directories exist (JWT keys + locally stored uploads).
#   2. Generates an RSA-2048 JWT signing key pair on first start when absent.
#   3. Drops privileges to the unprivileged "shopsphere" user and starts Quarkus.
set -eu

KEY_DIR="${JWT_KEY_DIR:-/deploy/keys}"
UPLOAD_DIR="${APP_UPLOAD_DIR:-/deploy/uploads}"
PRIVATE_KEY_LOCATION="${JWT_PRIVATE_KEY_LOCATION:-file:$KEY_DIR/private.pem}"
PUBLIC_KEY_LOCATION="${JWT_PUBLIC_KEY_LOCATION:-file:$KEY_DIR/public.pem}"

# Strip an optional "file:" scheme so openssl can write directly to the path.
PRIVATE_KEY_PATH="${PRIVATE_KEY_LOCATION#file:}"
PUBLIC_KEY_PATH="${PUBLIC_KEY_LOCATION#file:}"

mkdir -p "$(dirname "$PRIVATE_KEY_PATH")" "$(dirname "$PUBLIC_KEY_PATH")" "$UPLOAD_DIR"

if [ ! -s "$PRIVATE_KEY_PATH" ] || [ ! -s "$PUBLIC_KEY_PATH" ]; then
    echo "[entrypoint] Generating RSA-2048 key pair for JWT signing in $(dirname "$PRIVATE_KEY_PATH")"
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$PRIVATE_KEY_PATH" 2>/dev/null
    openssl rsa -pubout -in "$PRIVATE_KEY_PATH" -out "$PUBLIC_KEY_PATH" 2>/dev/null
    chmod 600 "$PRIVATE_KEY_PATH"
    chmod 644 "$PUBLIC_KEY_PATH"
fi

JAVA_OPTS="${JAVA_OPTS:-}"

if [ "$(id -u)" = "0" ]; then
    chown -R shopsphere:shopsphere "$(dirname "$PRIVATE_KEY_PATH")" "$(dirname "$PUBLIC_KEY_PATH")" "$UPLOAD_DIR"
    # shellcheck disable=SC2086
    exec su-exec shopsphere:shopsphere java $JAVA_OPTS -jar /deploy/app/quarkus-run.jar
fi

# shellcheck disable=SC2086
exec java $JAVA_OPTS -jar /deploy/app/quarkus-run.jar
