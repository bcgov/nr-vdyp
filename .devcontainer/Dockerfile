# Development toolchain only. The production images have their own Dockerfiles.
# Keep these versions aligned with .github/workflows/maven.yml and frontend/Dockerfile.
FROM maven:3.9-eclipse-temurin-17 AS java
FROM node:22.17.0-bookworm-slim AS node

FROM mcr.microsoft.com/devcontainers/base:bookworm

COPY --from=java /opt/java/openjdk /opt/java/openjdk
COPY --from=java /usr/share/maven /usr/share/maven
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules /usr/local/lib/node_modules

ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"

RUN ln -s /usr/share/maven/bin/mvn /usr/local/bin/mvn \
 && ln -s ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
 && ln -s ../lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx \
 # Login shells reset PATH, so set the Java location for them as well.
 && printf 'export JAVA_HOME=%s\nexport PATH="$JAVA_HOME/bin:$PATH"\n' "$JAVA_HOME" > /etc/profile.d/java.sh

# Libraries that Cypress needs to run a browser without a display.
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
    libasound2 libgbm1 libgtk-3-0 libnotify4 libnss3 libxss1 libxtst6 xauth xvfb \
 && rm -rf /var/lib/apt/lists/*

# Tools for the outbound firewall. See "Network access" in README.md.
RUN apt-get update \
 && apt-get install -y --no-install-recommends dnsmasq-base ipset iptables iproute2 \
 && rm -rf /var/lib/apt/lists/* \
 # With sudo, any process in the container could remove the firewall.
 && rm -f /etc/sudoers.d/vscode \
 && install -d -m 755 /etc/devcontainer-firewall

# Docker copies this ownership to the named volumes when it first creates them.
RUN install -d -o vscode -g vscode /home/vscode/.m2 \
    /workspaces/nr-vdyp /workspaces/nr-vdyp/frontend /workspaces/nr-vdyp/frontend/node_modules

# Copied into the image so that a change takes effect only after a rebuild.
COPY --chmod=644 allowed-domains.txt /etc/devcontainer-firewall/allowed-domains.txt
COPY --chmod=755 init-firewall.sh /usr/local/sbin/init-firewall.sh
