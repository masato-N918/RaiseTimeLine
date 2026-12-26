import { execFileSync } from 'node:child_process'
import { mkdirSync, writeFileSync } from 'node:fs'
import { cpus } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import type { FullResult, Reporter, TestCase, TestResult } from '@playwright/test/reporter'
import { median, METRICS } from './budgets.ts'
import { CONDITIONS } from './harness.ts'

const RESULTS = join(dirname(fileURLToPath(import.meta.url)), '..', 'results')

/** 計測値を表にし、全部の値を results/（Git 管理外）に JSON で残す。合否は各テストが決める。 */
export default class PerfReporter implements Reporter {
  private readonly samples: Record<string, number[]> = {}

  onTestEnd(_test: TestCase, result: TestResult) {
    const body = result.attachments.find((a) => a.name === 'samples')?.body
    if (body) Object.assign(this.samples, JSON.parse(body.toString()))
  }

  onEnd(result: FullResult) {
    const metrics = Object.entries(this.samples)
      .toSorted(([a], [b]) => a.localeCompare(b))
      .map(([id, values]) => {
        const { label, unit, budget } = METRICS[id]
        const mid = median(values)
        const verdict = budget === undefined ? '—' : mid <= budget ? 'OK' : 'NG'
        const range = { min: Math.min(...values), max: Math.max(...values) }
        return { id, label, unit, budget, median: mid, ...range, verdict, samples: values }
      })
    if (metrics.length === 0) return

    console.log(
      '\n| ID | 項目 | 中央値 | 最小 | 最大 | 基準 | 判定 |\n|---|---|---:|---:|---:|---:|---|',
    )
    for (const m of metrics) {
      const show = (v: number) => (m.unit === '' ? v.toFixed(3) : String(Math.round(v)))
      const cells = [m.id, m.unit ? `${m.label} (${m.unit})` : m.label, show(m.median), show(m.min)]
      console.log(`| ${[...cells, show(m.max), m.budget ?? '—', m.verdict].join(' | ')} |`)
    }

    const startedAt = result.startTime.toISOString()
    const git = (...args: string[]) => execFileSync('git', args, { encoding: 'utf8' }).trim()
    mkdirSync(RESULTS, { recursive: true })
    const file = join(RESULTS, `browser-perf-${startedAt.replaceAll(/[:.]/g, '-')}.json`)
    const report = {
      startedAt,
      durationMs: Math.round(result.duration),
      status: result.status,
      commit: git('rev-parse', '--short', 'HEAD'),
      uncommittedChanges: git('status', '--porcelain') !== '',
      cpu: cpus()[0].model,
      conditions: CONDITIONS,
      metrics,
    }
    writeFileSync(file, JSON.stringify(report, null, 2))
    console.log(`\n全部の値: ${file}`)
  }
}
