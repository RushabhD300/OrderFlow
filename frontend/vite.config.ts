/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// In dev, Vite serves the app and forwards API and login calls to Spring Boot,
// so the session and XSRF-TOKEN cookies stay same-origin exactly as in production.
const backend = process.env.BACKEND_URL ?? 'http://localhost:8080'

export default defineConfig({
  // Spring Boot serves the production build from /app/
  base: '/app/',
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      '/api': backend,
      '/users': backend,
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    restoreMocks: true,
  },
})
