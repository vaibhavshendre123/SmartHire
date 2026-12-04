# syntax=docker/dockerfile:1
# ===========================================================================
# SmartHire frontend - static SPA build served by nginx.
#
# Build context is the REPOSITORY ROOT (see docker-compose.yml), not
# frontend/, so that the single root .dockerignore governs this build too and
# frontend/.env cannot leak into the image.
#
# Two stages: node compiles the bundle, nginx serves the flat files. nginx is
# configured (see nginx.conf) to proxy /api to the backend service, so the
# browser talks to a single origin in Docker and CORS never enters the picture.
# ===========================================================================

FROM node:22-alpine AS build
WORKDIR /app

COPY frontend/package.json frontend/package-lock.json* ./
# npm ci when a lockfile is present, npm install when it is not. The lockfile
# is the reproducible path; the fallback keeps a fresh clone buildable before
# one has been committed.
RUN if [ -f package-lock.json ]; then npm ci; else npm install; fi

COPY frontend/ ./

# Same-origin API through the nginx proxy (see nginx.conf). Passed at build
# time because Vite inlines VITE_* variables when it compiles — they are not
# read at runtime, so an ENV in the final stage would do nothing at all.
#
# This ENV is set AFTER the COPY above on purpose: it outranks any .env file
# that slipped into the context, since Vite gives already-present process
# variables highest priority.
ARG VITE_API_BASE_URL=/api
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN npm run build

# ---------------------------------------------------------------------------
# Serve
# ---------------------------------------------------------------------------
FROM nginx:1.27-alpine

# Drop the default welcome page, which would otherwise shadow the SPA.
RUN rm -rf /usr/share/nginx/html/*

COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80
