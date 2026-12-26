/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// API は Spring Boot（8080）へ転送し、本番と同じく同一オリジンで動かす（docs/07_infrastructure.md）。
// 同一オリジンなので、リフレッシュトークンの Cookie もそのまま送受信できる。
// E2E テストは API_PROXY_TARGET で専用のバックエンドへ向ける（docs/11_e2e_test.md）
const proxy = {
  '/api': process.env.API_PROXY_TARGET ?? 'http://localhost:8080',
}

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: { proxy },
  preview: { proxy },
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
