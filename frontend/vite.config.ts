import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// Content-Security-Policy (report-only) for the web app, Security baseline design section 5.2. A reverse proxy sends the
// same text on a server (L-32). Switch to enforcing by renaming the header to Content-Security-Policy.
// img-src: tiles come from tile.openstreetmap.org (OD-31, no subdomain); data: is Leaflet's empty-tile placeholder image.
const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data: https://tile.openstreetmap.org",
  "font-src 'self'",
  "connect-src 'self'",
  "object-src 'none'",
  "base-uri 'none'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join('; ')

// Vite proxies /api to the backend gateway so browser cookies and calls share one origin (blueprint section 0).
// In Docker the target is the Compose service (API_PROXY_TARGET=http://gateway:8080).
export default defineConfig({
  plugins: [react(), tailwindcss()],
  // Same policy on the production build, for checking it before it is enforced.
  preview: {
    host: true,
    headers: { 'Content-Security-Policy-Report-Only': CSP },
  },
  server: {
    host: true,
    port: 5173,
    strictPort: true,
    headers: { 'Content-Security-Policy-Report-Only': CSP },
    // File-change events do not cross a Windows-drive bind mount (/mnt/d/...) into the container
    // (observed on WSL, 2026-11-12). VITE_USE_POLLING=true in .env turns on polling there; off by default.
    watch:
      process.env.VITE_USE_POLLING === 'true'
        ? { usePolling: true, interval: 300 }
        : undefined,
    proxy: {
      '/api': {
        target: process.env.API_PROXY_TARGET ?? 'http://localhost:8080',
      },
    },
  },
})
