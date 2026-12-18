FROM debian:bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends \
    bash coreutils zip unzip awscli openssl ca-certificates tzdata util-linux \
    && rm -rf /var/lib/apt/lists/*
# nrs.objectstore.gov.bc.ca chains to SwissSign RSA TLS Root CA 2022 - 1 (since 2026-12-16),
# which the Debian CA bundle does not include. Add it to the system store and make the
# AWS CLI, which otherwise uses its own bundled CA list, verify against that store.
COPY log-exporter/certs/*.crt /usr/local/share/ca-certificates/
RUN update-ca-certificates
ENV AWS_CA_BUNDLE=/etc/ssl/certs/ca-certificates.crt
COPY log-exporter/export-logs.sh /app/
USER 1001
ENTRYPOINT ["bash", "/app/export-logs.sh"]
