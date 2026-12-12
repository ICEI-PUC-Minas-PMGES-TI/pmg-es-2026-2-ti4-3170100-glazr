import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

import { demoApi } from './demo/demo-api'

export default defineConfig(({ mode }) => ({
  plugins: [tailwindcss(), react(), ...(mode === 'demo' ? [demoApi()] : [])],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    environmentOptions: {
      jsdom: { url: 'http://localhost/' },
    },
    globals: true,
    setupFiles: './src/test/setup.ts',
    css: true,
  },
}))
