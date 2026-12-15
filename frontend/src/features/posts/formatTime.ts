/** 投稿日時の表示（docs/03_screens.md）。画面は日本時間（JST）で表示する。 */

const parts = new Intl.DateTimeFormat('ja-JP', {
  timeZone: 'Asia/Tokyo',
  year: 'numeric',
  month: 'numeric',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

function jst(date: Date) {
  const p = Object.fromEntries(parts.formatToParts(date).map((x) => [x.type, x.value]))
  return {
    year: Number(p.year),
    month: Number(p.month),
    day: Number(p.day),
    hour: p.hour,
    minute: p.minute,
  }
}

/** 一覧用：たった今／3分前／5時間前／12月5日／2025年12月5日。 */
export function formatRelative(iso: string, now: Date = new Date()): string {
  const date = new Date(iso)
  const seconds = (now.getTime() - date.getTime()) / 1000
  if (seconds < 60) return 'たった今'
  if (seconds < 3600) return `${Math.floor(seconds / 60)}分前`
  if (seconds < 86400) return `${Math.floor(seconds / 3600)}時間前`
  const d = jst(date)
  if (d.year === jst(now).year) return `${d.month}月${d.day}日`
  return `${d.year}年${d.month}月${d.day}日`
}

/** 詳細用：2026年12月5日 12:10。 */
export function formatDetail(iso: string): string {
  const d = jst(new Date(iso))
  return `${d.year}年${d.month}月${d.day}日 ${d.hour}:${d.minute}`
}

/** プロフィールの登録日：2026年11月（日本時間）。 */
export function formatYearMonth(iso: string): string {
  const d = jst(new Date(iso))
  return `${d.year}年${d.month}月`
}
