import { defineConfig, devices } from '@playwright/test'

/** 機能 E2E テストの設定（docs/11_e2e_test.md）。 */
const FRONT = 'http://localhost:4173'
const BACKEND = 'http://localhost:8081'

/** ブラウザやスマートフォンで差が出やすい主要シナリオだけに付ける印。 */
const smoke = /@smoke/

export default defineConfig({
  testDir: './tests',
  fullyParallel: true,
  // 開発用 PC（メモリ 8GB）で、ブラウザ・アプリ・DB を同時に動かせる数
  workers: 3,
  // 不安定なテストを隠さないよう、再試行しない
  retries: 0,
  forbidOnly: !!process.env.CI,
  // CI では、失敗した箇所を PR の画面にも表示する（docs/12_ci.md）
  reporter: [
    ['list'],
    ['html', { open: 'never' }],
    ...(process.env.CI ? [['github'] as const] : []),
  ],
  use: {
    baseURL: FRONT,
    locale: 'ja-JP',
    timezoneId: 'Asia/Tokyo',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'chromium', use: devices['Desktop Chrome'], grepInvert: /@mobile/ },
    { name: 'firefox', use: devices['Desktop Firefox'], grep: smoke, grepInvert: /@mobile/ },
    { name: 'webkit', use: devices['Desktop Safari'], grep: smoke, grepInvert: /@mobile/ },
    { name: 'mobile-chrome', use: devices['Pixel 7'], grep: smoke },
    { name: 'mobile-safari', use: devices['iPhone 15'], grep: smoke },
  ],
  webServer: {
    // 本番と同じビルド結果を配信し、/api だけを E2E 用のバックエンドへ転送する
    command:
      `node scripts/check-backend.mjs ${BACKEND} bootRunE2e && ` +
      'npm --prefix ../frontend run build && ' +
      'npm --prefix ../frontend run preview -- --port 4173 --strictPort',
    url: FRONT,
    env: { API_PROXY_TARGET: BACKEND },
    reuseExistingServer: false,
    timeout: 120_000,
  },
})
