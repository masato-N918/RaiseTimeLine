export const TREND_STATS = ['count', 'med', 'p(95)', 'p(99)', 'max']

/** 基準を設けない API も結果に出すための、必ず成功する条件（k6 は条件のあるタグだけ集計を残す）。 */
export const RECORD_ONLY = ['max>=0']

const TAGGED_DURATION = /^http_req_duration\{(?:name|scenario):(.+)\}$/

/**
 * 結果をコンソールに Markdown の表で出し、全部の値を perf/results/ に JSON で残す。
 * 合否（thresholds）で終了コードが変わるのは k6 の標準の動きのまま。
 */
export function writeSummary(testName, data) {
  const ms = (v) => (v === undefined ? '-' : v.toFixed(0))
  const rows = []
  for (const [key, metric] of Object.entries(data.metrics).sort()) {
    const match = key.match(TAGGED_DURATION)
    if (!match || !metric.values.count) {
      continue
    }
    const v = metric.values
    const judged = Object.entries(metric.thresholds || {}).filter(([t]) => t !== RECORD_ONLY[0])
    const result = judged.length === 0 ? '-' : judged.every(([, t]) => t.ok) ? 'OK' : 'NG'
    rows.push(
      `| ${match[1]} | ${v.count} | ${ms(v.med)} | ${ms(v['p(95)'])} | ${ms(v['p(99)'])} | ${ms(v.max)} | ${result} |`,
    )
  }
  const { http_reqs, http_req_failed, checks, dropped_iterations } = data.metrics
  const lines = ['', `## ${testName}`, '']
  if (rows.length > 0) {
    lines.push(
      '| 対象 | 回数 | p50 (ms) | p95 (ms) | p99 (ms) | 最大 (ms) | 判定 |',
      '|---|---:|---:|---:|---:|---:|---|',
      ...rows,
      '',
    )
  }
  lines.push(
    `リクエスト: ${http_reqs.values.count}件（平均 ${http_reqs.values.rate.toFixed(1)}件/秒）` +
      ` / 失敗率: ${(http_req_failed.values.rate * 100).toFixed(2)}%` +
      ` / checks: ${checks ? (checks.values.rate * 100).toFixed(2) : '-'}%` +
      ` / 送れなかった操作: ${dropped_iterations ? dropped_iterations.values.count : 0}`,
    '',
  )
  const stamp = new Date().toISOString().replace(/[:.]/g, '-')
  return {
    stdout: lines.join('\n') + '\n',
    [`/perf/results/${testName}-${stamp}.json`]: JSON.stringify(data, null, 2),
  }
}
