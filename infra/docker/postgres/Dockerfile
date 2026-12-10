# syntax=docker/dockerfile:1
# NeuroRobot database: PostgreSQL 18, the major version backend/src/main/resources/db/migration/V1__init.sql states.
# Build from the repository root:  docker build -f infra/docker/postgres/Dockerfile .
# The image adds no extension (gen_random_uuid() is built in) and no schema: the schema belongs to Flyway.
# It exists so that the user, the health check and the pinned version live in one place.

FROM postgres:18.7-alpine@sha256:4239b4eefbca93fc6c8acc998198c6fdccfdf74d1c05f4aebf882998bdc01411
# UID 70 of the base image. The named volume is created from /var/lib/postgresql of the image, which this user owns.
USER postgres
EXPOSE 5432
# Shell form, so that the variables of the container expand at run time. -h 127.0.0.1: the check stays red
# while the initialisation server listens on the socket only.
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --start-interval=1s --retries=5 \
  CMD pg_isready -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" || exit 1

ARG VERSION=dev
ARG REVISION=unknown
ARG CREATED=unknown
LABEL org.opencontainers.image.title="neurorobot-postgres" \
      org.opencontainers.image.source="https://github.com/IhorPrivate/neurorobot" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${REVISION}" \
      org.opencontainers.image.created="${CREATED}"
