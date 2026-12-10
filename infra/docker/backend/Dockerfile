# syntax=docker/dockerfile:1
# NeuroRobot backend: Spring Boot 4.1 on Java 25.
# Build from the repository root:  docker build -f infra/docker/backend/Dockerfile .
# Base images are pinned by tag and digest; refresh the digests in a pull request of their own.

FROM maven:3.10.2-eclipse-temurin-25-noble@sha256:0785522c3d1bd828216ad5c4b4dc4f1a1bc3b24df6a9191086b7ff19b5f3ee05 AS build
WORKDIR /src
# The pom first: the dependency layer is rebuilt only when the pom changes. It is a layer and not a
# cache mount on purpose, because the CI layer cache (type=gha) stores layers and not cache mounts.
COPY backend/pom.xml ./
RUN mvn -B -ntp -q dependency:go-offline
# Production sources only. Tests run in the `backend` job of CI: Testcontainers cannot start inside a build.
COPY backend/src/main src/main
RUN mvn -B -ntp -Dmaven.test.skip=true package \
 && cp target/neurorobot-backend.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination /extracted \
 && mkdir -p /extracted/dependencies /extracted/spring-boot-loader /extracted/snapshot-dependencies /extracted/application

FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd AS runtime
RUN useradd --uid 10001 --user-group --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
# One layer per kind of content, least often changed first: a commit normally replaces only the last one.
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
# The heap follows the memory limit of the container (compose or the ECS task); never set -Xmx here.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -XX:+UseCompactObjectHeaders" \
    SERVER_PORT=8080
USER 10001
EXPOSE 8080
# bash /dev/tcp instead of curl: the JRE image has no HTTP client. ECS ignores this instruction, so the
# task definition repeats the command (infra/terraform/env/ecs.tf).
HEALTHCHECK --interval=15s --timeout=3s --start-period=90s --start-interval=3s --retries=4 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /actuator/health HTTP/1.0\\r\\n\\r\\n' >&3 && grep -q '\"status\":\"UP\"' <&3"]
# Exec form: java is PID 1 and receives SIGTERM, so `server.shutdown: graceful` works.
ENTRYPOINT ["java", "-jar", "application.jar"]

ARG VERSION=dev
ARG REVISION=unknown
ARG CREATED=unknown
LABEL org.opencontainers.image.title="neurorobot-backend" \
      org.opencontainers.image.source="https://github.com/IhorPrivate/neurorobot" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${REVISION}" \
      org.opencontainers.image.created="${CREATED}"
