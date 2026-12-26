import { defineConfig, devices } from '@playwright/test'

/** ブラウザ性能テストの設定（docs/11_e2e_test.md 6章）。k6 と同じ計測用のバックエンドとデータを使う。 */
const FRONT = 'http://localhost:4174'
const BACKEND = 'http://localhost:8080'

export default defineConfig({
  testDir: './perf',
  testMatch: '*.perf.ts',
  // 計測どうしが CPU を取り合わないよう、必ず 1 つずつ実行する
  workers: 1,
  retries: 0,
  timeout: 180_000,
  reporter: [['list'], ['./perf/reporter.ts']],
  use: {
    ...devices['Desktop Chrome'],
    baseURL: FRONT,
    locale: 'ja-JP',
    timezoneId: 'Asia/Tokyo',
    actionTimeout: 15_000,
    // 記録そのものが計測に影響するので、トレースやスクリーンショットは取らない
    trace: 'off',
    screenshot: 'off',
  },
  webServer: {
    command:
      `node scripts/check-backend.mjs ${BACKEND} bootRunPerf && ` +
      'npm --prefix ../frontend run build && ' +
      'npm --prefix ../frontend run preview -- --port 4174 --strictPort',
    url: FRONT,
    env: { API_PROXY_TARGET: BACKEND },
    reuseExistingServer: false,
    timeout: 120_000,
  },
})
