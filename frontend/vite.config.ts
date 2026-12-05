/// <reference types="vitest/config" />
import { tanstackRouter } from '@tanstack/router-plugin/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'
import { configDefaults } from 'vitest/config'

// 3000 と 8080 は他のアプリが使っていることがあるので避ける。
// フロントエンドは Vite の既定の 5173、バックエンドは 18080(backend の application.yml)。
// E2E(playwright.config.ts)は開発用のサーバーと別のポートで動かすので、FRONTEND_PORT と BACKEND_URL で変えられる。
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '')
  return {
    // The router plugin must come before the React plugin.
    plugins: [tanstackRouter({ target: 'react', autoCodeSplitting: true }), react()],
    server: {
      port: Number(env.FRONTEND_PORT ?? 5173),
      strictPort: true,
      // Same-origin in development, so the backend needs no CORS setup.
      proxy: { '/api': env.BACKEND_URL ?? 'http://localhost:18080' },
    },
    test: {
      environment: 'jsdom',
      globals: true,
      setupFiles: ['./src/test/setup.ts'],
      // The Playwright tests in e2e/ run against the running application (npm run e2e), not in Vitest.
      exclude: [...configDefaults.exclude, 'e2e/**'],
    },
  }
})
