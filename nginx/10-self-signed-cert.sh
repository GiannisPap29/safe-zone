#!/bin/sh
# Creates a self-signed certificate for localhost on the first start. It is kept in the nginx_certs volume,
# so it survives restarts, and is never committed. Browsers show a warning for it (expected, ADR-008).
set -e

CERT_DIR=/etc/nginx/certs
if [ -f "$CERT_DIR/server.crt" ] && [ -f "$CERT_DIR/server.key" ]; then
    exit 0
fi

mkdir -p "$CERT_DIR"
openssl req -x509 -nodes -newkey rsa:2048 -days 365 \
    -keyout "$CERT_DIR/server.key" -out "$CERT_DIR/server.crt" \
    -subj "/CN=localhost" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"
chmod 600 "$CERT_DIR/server.key"
echo "10-self-signed-cert.sh: created a self-signed certificate for localhost"
