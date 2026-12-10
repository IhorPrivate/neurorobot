# syntax=docker/dockerfile:1
# NeuroRobot frontend: the Vite build of the SPA served by nginx, which also proxies /api and /ws.
# Build from the repository root:  docker build -f infra/docker/frontend/Dockerfile .
# Base images are pinned by tag and digest; refresh the digests in a pull request of their own.

FROM node:24.24.0-alpine@sha256:0b019592717d952c939500c73f855a8441f7b6d0b9ad4b4cdcaf086c7de477c4 AS build
WORKDIR /src
# Node 24 ships corepack; it reads the Yarn version from the packageManager field of package.json.
ENV COREPACK_ENABLE_DOWNLOAD_PROMPT=0
RUN corepack enable
# Manifest and lockfile first: the install layer is rebuilt only when a dependency changes.
COPY frontend/package.json frontend/yarn.lock frontend/.yarnrc.yml ./
RUN --mount=type=cache,target=/root/.yarn/berry/cache yarn install --immutable
# What arrives here is decided by the allow-list in Dockerfile.dockerignore (no tests, no node_modules).
COPY frontend/ ./
RUN yarn build

# The official image, run without root: an own nginx.conf keeps the pid and the temporary files in /tmp,
# the server listens on 8080 and the process is UID 101 (the nginx user of the image).
FROM nginx:1.30.9-alpine@sha256:d73f82764762e5dcbc78a3c33a6d5834d00552cc2f32455e9da7cc7763e2d1c5 AS runtime
# conf.d must be writable by UID 101: the entrypoint of the image renders templates/*.template into it.
RUN rm -rf /usr/share/nginx/html/* /etc/nginx/conf.d/default.conf \
 && chown 101:101 /etc/nginx/conf.d
COPY infra/docker/frontend/nginx/nginx.conf /etc/nginx/nginx.conf
COPY infra/docker/frontend/nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /src/dist/ /usr/share/nginx/html/
# Defaults for the compose network; the env file or the ECS task definition replaces them.
ENV BACKEND_ORIGIN=http://backend:8080 \
    NGINX_RESOLVER=127.0.0.11
USER 101
EXPOSE 8080
# ECS ignores this instruction, so the task definition repeats the command (infra/terraform/env/ecs.tf).
HEALTHCHECK --interval=15s --timeout=3s --start-period=15s --start-interval=1s --retries=3 \
  CMD wget -q --spider http://127.0.0.1:8080/healthz || exit 1

ARG VERSION=dev
ARG REVISION=unknown
ARG CREATED=unknown
LABEL org.opencontainers.image.title="neurorobot-frontend" \
      org.opencontainers.image.source="https://github.com/IhorPrivate/neurorobot" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${REVISION}" \
      org.opencontainers.image.created="${CREATED}"
