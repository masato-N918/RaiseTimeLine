import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import type { Post } from '../../../api/posts'
import { useToggleLike } from '../queries'

/** 失敗のメッセージを出しておく時間（ミリ秒）。 */
const ERROR_DISPLAY_MS = 4000

/**
 * いいねボタンといいね数（F07）。
 *
 * - ボタンはトグル。押した直後に見た目と件数を切り替え、失敗したら元に戻してメッセージを出す（NFR-41）
 * - 件数を押すと、いいねしたユーザ一覧（S09）へ移る
 */
export function LikeButton({ post }: { post: Post }) {
  const toggleLike = useToggleLike()
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!error) return
    const timer = setTimeout(() => setError(null), ERROR_DISPLAY_MS)
    return () => clearTimeout(timer)
  }, [error])

  const onClick = () => {
    setError(null)
    toggleLike.mutate(
      { postId: post.id, like: !post.likedByMe },
      {
        onError: (e) =>
          setError(
            e instanceof ApiError && e.code === 'POST_NOT_FOUND'
              ? 'この投稿は削除されました'
              : 'いいねできませんでした',
          ),
      },
    )
  }

  return (
    <span className="relative flex items-center gap-1">
      <button
        type="button"
        aria-label={post.likedByMe ? 'いいねを取り消す' : 'いいねする'}
        aria-pressed={post.likedByMe}
        onClick={onClick}
        className={`-m-1 rounded-full p-1 hover:bg-like/10 hover:text-like ${post.likedByMe ? 'text-like' : ''}`}
      >
        {post.likedByMe ? '♥' : '♡'}
      </button>
      <Link
        to={`/posts/${post.id}/likes`}
        aria-label={`いいね ${post.likeCount}件`}
        className={`hover:underline ${post.likedByMe ? 'text-like' : ''}`}
      >
        {post.likeCount}
      </Link>
      {error && (
        <span
          role="alert"
          className="absolute top-full left-0 z-10 mt-1 rounded bg-black/80 px-2 py-1 text-xs whitespace-nowrap text-white"
        >
          {error}
        </span>
      )}
    </span>
  )
}
