import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// PRD 10.6: geliştirmede /api istekleri backend'e yönlendirilir. Varsayılan 8080; 8080 doluysa
// ALERTFLOW_API_URL=http://localhost:8081 npm run dev
const apiTarget = process.env.ALERTFLOW_API_URL ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': apiTarget,
      '/actuator': apiTarget,
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.js'],
    css: false,
  },
})
