# Multi-arch base image: `docker buildx imagetools inspect` showed linux/amd64 + linux/arm64 (2026-11-09).
# Dependencies are installed inside the image so Linux native packages match the container, not the host.
FROM node:26.14.0-alpine3.24@sha256:0b8e30cad39525bc7475b098af04fae90f37a981945a51bc129288087ec9129f
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
EXPOSE 5173
CMD ["npm", "run", "dev"]
