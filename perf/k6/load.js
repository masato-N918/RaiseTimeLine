// 性能要件の合否判定：100ユーザの同時利用（docs/10_performance_test.md 4章・5章）
import { sleep } from 'k6'
import exec from 'k6/execution'
import { between, pollNewCount, randomAction, readWorstCaseTimeline } from './lib/actions.js'
import { loginAll, WORST_CASE_USER } from './lib/auth.js'
import { RECORD_ONLY, TREND_STATS, writeSummary } from './lib/summary.js'

// ウォームアップのように短く流すときは -e RAMP=10s -e HOLD=50s のように変える。
// アクセストークンが15分で切れるので、合計12分以内にする
const RAMP = __ENV.RAMP || '1m'
const HOLD = __ENV.HOLD || '5m'

const NORMAL_USERS = WORST_CASE_USER - 1
const NFR = [`p(95)<${__ENV.P95_LIMIT || 500}`]

const thresholds = {
  http_req_failed: ['rate<0.01'],
  checks: ['rate>0.99'],
}
// NFR-11・NFR-13
for (const name of [
  'timeline_all',
  'timeline_all_next',
  'timeline_following',
  'timeline_following_next',
  'timeline_following_worst',
  'timeline_following_worst_next',
  'users_search',
  'users_search_short',
]) {
  thresholds[`http_req_duration{name:${name}}`] = NFR
}
// 基準はなく、値だけ記録する
for (const name of [
  'timeline_new_count',
  'post_detail',
  'comments_list',
  'profile',
  'user_posts',
  'like',
  'unlike',
  'post_create',
  'comment_create',
]) {
  thresholds[`http_req_duration{name:${name}}`] = RECORD_ONLY
}

export const options = {
  scenarios: {
    users: {
      executor: 'ramping-vus',
      exec: 'normalUser',
      startVUs: 0,
      stages: [
        { duration: RAMP, target: NORMAL_USERS },
        { duration: HOLD, target: NORMAL_USERS },
      ],
    },
    // 最悪ケースのユーザは1人だけなので、同じ時間ずっと読み続けて回数をかせぐ
    worst_case: {
      executor: 'ramping-vus',
      exec: 'worstCaseUser',
      startVUs: 1,
      stages: [
        { duration: RAMP, target: 1 },
        { duration: HOLD, target: 1 },
      ],
    },
  },
  summaryTrendStats: TREND_STATS,
  thresholds,
}

export const setup = () => loginAll()

export function normalUser(tokens) {
  const number = ((exec.vu.idInTest - 1) % NORMAL_USERS) + 1
  const user = { number, token: tokens[number - 1] }
  randomAction(user)
  pollNewCount(user)
  sleep(between(2, 5))
}

export function worstCaseUser(tokens) {
  readWorstCaseTimeline(tokens[WORST_CASE_USER - 1])
  sleep(between(2, 5))
}

export const handleSummary = (data) => writeSummary('load', data)
