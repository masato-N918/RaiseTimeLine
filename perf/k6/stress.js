// 限界を知る：1秒あたりの操作数を段階的に増やす（docs/10_performance_test.md 4章）。合否は付けない
import exec from 'k6/execution'
import * as api from './lib/api.js'
import { loginAll, WORST_CASE_USER } from './lib/auth.js'
import { RECORD_ONLY, TREND_STATS, writeSummary } from './lib/summary.js'

/** 1秒あたりのリクエスト数。-e RATES=50,100 のように変えられる。 */
const RATES = (__ENV.RATES || '25,50,100,150,200,300,400').split(',').map(Number)
const STEP_SECONDS = 30
/** 前の段の処理待ちが次の段に混ざらないように空ける時間。 */
const GAP_SECONDS = 10

const scenarios = {}
const thresholds = {}
RATES.forEach((rate, i) => {
  const name = `rps_${String(rate).padStart(4, '0')}`
  // 応答が遅くなっても同じ間隔で送り続ける（constant-arrival-rate）。人数固定だと、遅いときに負荷が下がり限界が見えない
  scenarios[name] = {
    executor: 'constant-arrival-rate',
    rate,
    timeUnit: '1s',
    duration: `${STEP_SECONDS}s`,
    startTime: `${i * (STEP_SECONDS + GAP_SECONDS)}s`,
    preAllocatedVUs: Math.min(rate, 300),
    maxVUs: 300,
    gracefulStop: `${GAP_SECONDS}s`,
  }
  // 段ごとの集計を結果に残す
  thresholds[`http_req_duration{scenario:${name}}`] = RECORD_ONLY
  thresholds[`http_req_failed{scenario:${name}}`] = ['rate>=0']
  thresholds[`dropped_iterations{scenario:${name}}`] = ['count>=0']
})

export const options = { scenarios, thresholds, summaryTrendStats: TREND_STATS }

export function setup() {
  const tokens = loginAll()
  // 論理削除済みの投稿（404）を避けるため、実際に表示されている投稿を使う
  const postIds = api.timeline(tokens[0], 'all').items.map((p) => p.id)
  return { tokens, postIds }
}

/** 1回の操作 = 1リクエスト。読み取りの中心であるタイムラインと、投稿の詳細・検索を混ぜる。 */
export default function ({ tokens, postIds }) {
  const token = tokens[exec.scenario.iterationInTest % (WORST_CASE_USER - 1)]
  const r = Math.random()
  if (r < 0.5) {
    api.timeline(token, 'all')
  } else if (r < 0.85) {
    api.timeline(token, 'following')
  } else if (r < 0.95) {
    api.getPost(token, postIds[exec.scenario.iterationInTest % postIds.length])
  } else {
    api.searchUsers(token, 'さくら')
  }
}

export const handleSummary = (data) => writeSummary('stress', data)
