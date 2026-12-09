# JVM images of the backend and the batch service, for the user manual stack
# only (VDYP-1511). docker-compose.user-manual.yml builds them:
#
#   docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.user-manual.yml up -d --build --no-deps vdyp-backend vdyp-batch
#
# backend/Dockerfile and batch/Dockerfile, which production uses, compile
# GraalVM native images, and each local build of them takes about ten minutes.
# These images run the same code on a JVM instead, and keep the downloaded
# Maven dependencies in a BuildKit cache between builds. Production images are
# not built from this file.
#
# Each target builds only the modules its service needs (-pl ... -am), in one
# Maven reactor, so nothing is installed to the local repository and the two
# builds can run at the same time.

ARG MAVEN_IMAGE=maven:3.9-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320
ARG JRE_IMAGE=eclipse-temurin:21-jre@sha256:6685f53f44eb3e4878625c6995e05384066e9d400df2eb18fcc7888740492ec7

# ---------------------------------------------------------------------------
# Sources shared by both builds. user-manual.Dockerfile.dockerignore keeps
# build output (target/) out of the copy.
# ---------------------------------------------------------------------------
FROM ${MAVEN_IMAGE} AS sources
WORKDIR /project
COPY pom.xml ./
# Maven reads the POM of every module the root POM lists, even those it does
# not build, so each build also needs the POMs of the other modules.
COPY vdyp-test-oracle/pom.xml ./vdyp-test-oracle/
COPY backend/pom.xml ./backend/
COPY batch/pom.xml ./batch/
COPY buildtools ./buildtools
COPY lib ./lib

# Maven options shared by both builds: no tests, no formatting, one thread per
# core. ENV, not ARG, so that the build stages based on this one see it.
ENV VDYP_MAVEN_ARGS="--batch-mode --no-transfer-progress -DskipTests -Dformatter.skip -T 1C"

# ---------------------------------------------------------------------------
# Backend (Quarkus, fast-jar layout in target/quarkus-app)
# ---------------------------------------------------------------------------
FROM sources AS backend-build
COPY backend ./backend
RUN --mount=type=cache,id=vdyp-user-manual-m2-backend,target=/root/.m2,sharing=locked \
    mvn ${VDYP_MAVEN_ARGS} -pl buildtools,backend -am package

FROM ${JRE_IMAGE} AS backend
WORKDIR /work
COPY --from=backend-build --chown=1001:0 /project/backend/target/quarkus-app/ /deployments/
RUN chown 1001:0 /work
USER 1001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-Dquarkus.http.host=0.0.0.0", "-jar", "/deployments/quarkus-run.jar"]

# ---------------------------------------------------------------------------
# Batch service (Spring Boot executable jar)
# ---------------------------------------------------------------------------
FROM sources AS batch-build
COPY batch ./batch
RUN --mount=type=cache,id=vdyp-user-manual-m2-batch,target=/root/.m2,sharing=locked \
    mvn ${VDYP_MAVEN_ARGS} -pl buildtools,batch -am package && \
    cp batch/target/vdyp-batch-*.jar /project/vdyp-batch.jar

FROM ${JRE_IMAGE} AS batch
WORKDIR /app
COPY --from=batch-build /project/vdyp-batch.jar /app/vdyp-batch.jar
RUN mkdir -p /app/work && \
    chown -R 1001:0 /app && \
    chmod -R g=u /app
USER 1001
EXPOSE 8081
ENV BATCH_ROOT_DIRECTORY=/app/work
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "/app/vdyp-batch.jar"]
