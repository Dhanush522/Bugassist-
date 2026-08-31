import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Dev server runs on http://localhost:5173 — has to match the backend's CORS config.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Optional proxy so the frontend can hit "/api/..." without hitting CORS in dev.
    // Not actually needed since src/api/client.js already uses the full URL —
    // just here as a fallback.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
