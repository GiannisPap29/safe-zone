# HTTPS entry point (ADR-008): the only container with a published port (443).
# Serves the Angular app and forwards /api/** to the gateway.
# Build context: the repo root (docker-compose.yml), because it needs both frontend/ and nginx/.

# ---- Build: the Angular app (Node 24; the Angular CLI needs Node >= 22.22.3) ----
FROM node:24.15.0-bookworm-slim AS frontend
WORKDIR /frontend
ENV NG_CLI_ANALYTICS=false

COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund

COPY frontend/ ./
RUN npx ng build

# ---- Runtime: nginx with the built app ----
FROM nginx:1.28.0-alpine

# openssl generates the self-signed certificate on first start (see 10-self-signed-cert.sh)
RUN apk add --no-cache openssl

COPY nginx/nginx.conf /etc/nginx/conf.d/default.conf
COPY nginx/10-self-signed-cert.sh /docker-entrypoint.d/
RUN chmod +x /docker-entrypoint.d/10-self-signed-cert.sh

COPY --from=frontend /frontend/dist/frontend/browser/ /usr/share/nginx/html/

EXPOSE 443
