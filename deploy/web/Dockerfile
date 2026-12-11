# Web image for staging (Staging deployment feature, design 5.3): the built React app served by Caddy, which is also the
# HTTPS front door and forwards /api/* to the gateway. Build from the repository root:
#   docker build -f deploy/web/Dockerfile -t faircourt-web .
# The local development image (frontend/Dockerfile, Vite dev server) is not changed by this file.

# Build stage: same pinned Node image as frontend/Dockerfile (multi-arch, checked 2026-11-09).
FROM node:24.22.2-alpine3.24@sha256:a34ab6d7f6f4813f4d0c5469d74685604b962fbdbf5793a7bc7b4998ecb867c8 AS build
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# Runtime: Caddy 2.11.9, pinned by its multi-arch index digest (linux/amd64 + linux/arm64/v8, checked 2026-12-11).
# The image's default command runs /etc/caddy/Caddyfile; certificates are kept in /data (a volume in the Compose file).
FROM caddy:2.11.9-alpine@sha256:003a97808e781aa9f7e75cc2f43d34d461099031faf5e20faefb9f61126836f0 AS runtime
COPY deploy/web/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /app/dist /srv
