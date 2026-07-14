import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Vite dev server runs on http://localhost:5173 (matches the backend CORS config).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Optional proxy: lets the frontend call "/api/..." without CORS in dev.
    // The app uses the full URL from src/api/client.js by default, so this is
    // a convenience fallback.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
