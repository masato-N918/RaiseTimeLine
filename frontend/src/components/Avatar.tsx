import type { UserSummary } from '../api/client'

const COLORS = ['#1d9bf0', '#7856ff', '#f91880', '#00ba7c', '#ff7a00', '#5c6bc0', '#26a69a']

/** 名前から決まる色（既定アイコン用、mock/js/util.js の colorFor と同じ）。 */
function colorFor(seed: string) {
  let h = 0
  for (const ch of seed) h = (h * 31 + (ch.codePointAt(0) ?? 0)) >>> 0
  return COLORS[h % COLORS.length]
}

/** ユーザのアイコン。画像（F09）がないときは表示名の頭文字を丸く表示する。 */
export function Avatar({ user, size = 40 }: { user: UserSummary; size?: number }) {
  const style = { width: size, height: size }
  if (user.avatarUrl) {
    // 保存は元の画像のまま。表示で正方形に切り抜く（F09 4章）
    return (
      <img
        src={user.avatarUrl}
        alt=""
        style={style}
        className="shrink-0 rounded-full bg-hover object-cover"
      />
    )
  }
  return (
    <span
      aria-hidden
      style={{ ...style, backgroundColor: colorFor(user.username), fontSize: size * 0.42 }}
      className="flex shrink-0 items-center justify-center rounded-full font-bold text-white"
    >
      {[...user.displayName][0] ?? '?'}
    </span>
  )
}
