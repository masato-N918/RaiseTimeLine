import { useEffect, useState } from 'react'
import { useToggleFollow } from '../queries'

/** 失敗のメッセージを出しておく時間（ミリ秒）。 */
const ERROR_DISPLAY_MS = 4000

type FollowTarget = {
  username: string
  displayName: string
  isMe: boolean
  isFollowing: boolean
  isFollowedBy: boolean
}

/**
 * フォローボタン（F10 5章）。
 *
 * - 未フォロー：「フォローする」（塗りつぶし）。相手が自分をフォロー中なら「フォローバック」
 * - フォロー中：「フォロー中」（枠線）。マウスを乗せると赤い「フォロー解除」に変わる。解除は確認なしですぐ行う
 * - 自分：何も出さない
 *
 * 押した直後に切り替え（楽観的更新）、失敗したら戻して「フォローできませんでした」を出す。
 */
export function FollowButton({ user, small = false }: { user: FollowTarget; small?: boolean }) {
  const toggleFollow = useToggleFollow()
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!error) return
    const timer = setTimeout(() => setError(null), ERROR_DISPLAY_MS)
    return () => clearTimeout(timer)
  }, [error])

  if (user.isMe) return null

  const onClick = () => {
    setError(null)
    const follow = !user.isFollowing
    toggleFollow.mutate(
      { username: user.username, follow },
      {
        onError: () =>
          setError(follow ? 'フォローできませんでした' : 'フォローを解除できませんでした'),
      },
    )
  }

  const size = small ? 'px-3 py-1 text-sm' : 'px-4 py-1.5'
  return (
    <span className="relative shrink-0">
      {user.isFollowing ? (
        <button
          type="button"
          onClick={onClick}
          aria-label={`${user.displayName}さんのフォローを解除`}
          className={`group rounded-full border border-input font-bold hover:border-danger/40 hover:bg-danger/10 hover:text-danger ${size}`}
        >
          <span className="group-hover:hidden">フォロー中</span>
          <span className="hidden group-hover:inline">フォロー解除</span>
        </button>
      ) : (
        <button
          type="button"
          onClick={onClick}
          aria-label={`${user.displayName}さんを${user.isFollowedBy ? 'フォローバック' : 'フォロー'}`}
          className={`rounded-full bg-text font-bold text-white hover:opacity-85 ${size}`}
        >
          {user.isFollowedBy ? 'フォローバック' : 'フォローする'}
        </button>
      )}
      {error && (
        <span
          role="alert"
          className="absolute top-full right-0 z-10 mt-1 rounded bg-black/80 px-2 py-1 text-xs whitespace-nowrap text-white"
        >
          {error}
        </span>
      )}
    </span>
  )
}

/** 「フォローされています」ラベル（相手が自分をフォローしているとき、F10・F11）。 */
export function FollowedByBadge({ user }: { user: { isMe: boolean; isFollowedBy: boolean } }) {
  if (user.isMe || !user.isFollowedBy) return null
  return (
    <span className="ml-1 rounded bg-hover px-1 py-0.5 text-xs whitespace-nowrap text-sub">
      フォローされています
    </span>
  )
}
