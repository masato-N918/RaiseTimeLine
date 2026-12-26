/**
 * 計測する項目と基準（docs/11_e2e_test.md 6.3）。中央値が budget を超えたら失敗。budget がなければ記録だけ。
 * 基準を変えるときは、理由を設計書に残す。
 */
export type Metric = { label: string; unit: 'ms' | '' | 'KB' | '件'; budget?: number }

const LCP = 2500
const pages = {
  login: 'ログイン画面',
  timeline: 'タイムライン',
  post: '投稿の詳細',
  profile: 'プロフィール',
} as const

export type PageName = keyof typeof pages

const pageMetrics = Object.fromEntries(
  Object.entries(pages).flatMap(([key, name]): [string, Metric][] => [
    [`P01.lcp.${key}`, { label: `LCP：${name}`, unit: 'ms', budget: LCP }],
    [`P01.fcp.${key}`, { label: `FCP：${name}`, unit: 'ms' }],
    [`P01.ttfb.${key}`, { label: `TTFB：${name}`, unit: 'ms' }],
    [`P02.cls.${key}`, { label: `CLS：${name}`, unit: '', budget: 0.1 }],
    [`P11.requests.${key}`, { label: `リクエスト数：${name}`, unit: '件' }],
    [`P11.longtask.${key}`, { label: `長いタスクの合計：${name}`, unit: 'ms' }],
  ]),
)

export const METRICS: Record<string, Metric> = {
  ...pageMetrics,
  'P02.cls.session': { label: 'CLS：一連の操作', unit: '', budget: 0.1 },
  'P03.inp.session': { label: 'INP：一連の操作', unit: 'ms', budget: 200 },
  'P04.login': { label: 'ログイン → タイムライン', unit: 'ms', budget: 2500 },
  'P05.tab': { label: 'タブの切り替え', unit: 'ms', budget: 1000 },
  'P05.post': { label: '投稿の詳細を開く', unit: 'ms', budget: 1000 },
  'P05.profile': { label: 'プロフィールを開く', unit: 'ms', budget: 1000 },
  'P06.scroll': { label: '続きの20件（2〜5ページ目）', unit: 'ms', budget: 1000 },
  'P07.search': { label: 'ユーザ検索（待ち時間 300ms を含む）', unit: 'ms', budget: 1300 },
  'P08.create': { label: '投稿 → 先頭に出る', unit: 'ms', budget: 1000 },
  'P09.like': { label: 'いいね → 見た目が変わる', unit: 'ms', budget: 100 },
  'P10.worst': { label: 'LCP：「フォロー中」（最悪ケース）', unit: 'ms', budget: LCP },
  'P11.assets': { label: 'JS・CSS の転送量', unit: 'KB' },
}

export function median(values: number[]): number {
  const sorted = values.toSorted((a, b) => a - b)
  const mid = Math.floor(sorted.length / 2)
  return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2
}
