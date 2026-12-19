/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // API は Spring Boot（8080）へ転送し、本番と同じく同一オリジンで動かす（docs/07_infrastructure.md）。
    // 同一オリジンなので、リフレッシュトークンの Cookie もそのまま送受信できる
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    // カバレッジ（npm run test:coverage。docs/08_dev_plan.md 2章）。レポートは coverage/index.html
    coverage: {
      provider: 'v8',
      reporter: ['text-summary', 'html'],
      include: ['src/**/*.{ts,tsx}'],
      exclude: ['src/test/**', 'src/main.tsx', 'src/**/*.test.{ts,tsx}'],
    },
  },
})
