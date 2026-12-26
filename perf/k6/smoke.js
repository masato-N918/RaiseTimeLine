// 動作確認：1ユーザで30秒、すべての操作を順に行う（docs/10_performance_test.md 4章）
import { sleep } from 'k6'
import { everyAction, readWorstCaseTimeline } from './lib/actions.js'
import { loginAll, WORST_CASE_USER } from './lib/auth.js'
import { TREND_STATS, writeSummary } from './lib/summary.js'

export const options = {
  vus: 1,
  duration: '30s',
  summaryTrendStats: TREND_STATS,
  thresholds: { http_req_failed: ['rate==0'], checks: ['rate==1'] },
}

export const setup = () => loginAll()

export default function (tokens) {
  everyAction({ number: 1, token: tokens[0] })
  readWorstCaseTimeline(tokens[WORST_CASE_USER - 1])
  sleep(1)
}

export const handleSummary = (data) => writeSummary('smoke', data)
