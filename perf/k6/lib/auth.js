import http from 'k6/http'
import { fail } from 'k6'
import { BASE_URL } from './api.js'

/** perf/seed.sql が作るユーザ（perf_001〜perf_100）。 */
export const USER_COUNT = 100
/** 最悪ケースのユーザ（休眠ユーザだけをフォロー）。docs/10_performance_test.md 3章 */
export const WORST_CASE_USER = 100
/** この番号からは休眠ユーザ。投稿すると最悪ケースが崩れるので、投稿させない。 */
export const FIRST_DORMANT_USER = 96

const PASSWORD = 'perf-password-1'
const BATCH_SIZE = 10

/**
 * 全ユーザでログインし、アクセストークンの配列（添字 = ユーザ番号 - 1）を返す。setup() から呼ぶ。
 * BCrypt は意図的に重いので、計測の前に済ませておく。
 */
export function loginAll() {
  const tokens = []
  for (let first = 1; first <= USER_COUNT; first += BATCH_SIZE) {
    const requests = []
    for (let n = first; n < first + BATCH_SIZE && n <= USER_COUNT; n++) {
      requests.push({
        method: 'POST',
        url: `${BASE_URL}/auth/login`,
        body: JSON.stringify({
          email: `perf_${String(n).padStart(3, '0')}@example.com`,
          password: PASSWORD,
        }),
        params: { headers: { 'Content-Type': 'application/json' }, tags: { name: 'login' } },
      })
    }
    for (const res of http.batch(requests)) {
      if (res.status !== 200) {
        fail(`ログインに失敗しました（status=${res.status}）。perf/seed.sql を流したか確認してください`)
      }
      tokens.push(res.json('accessToken'))
    }
  }
  return tokens
}
