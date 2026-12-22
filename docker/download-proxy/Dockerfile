FROM nginx:stable-alpine

RUN apk add --no-cache ca-certificates \
    && rm -f /etc/nginx/conf.d/default.conf

COPY default.conf.template /etc/nginx/templates/default.conf.template
COPY --chmod=0755 15-external-store-proxy.envsh /docker-entrypoint.d/15-external-store-proxy.envsh

ENV LISTEN_PORT=8080 \
    REQUEST_RATE=20r/s \
    REQUEST_BURST=100 \
    CONNECTION_LIMIT=20 \
    TRUSTED_CERTIFICATE=/etc/ssl/certs/ca-certificates.crt

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s CMD wget -q -O /dev/null "http://127.0.0.1:${LISTEN_PORT}/healthz" || exit 1
