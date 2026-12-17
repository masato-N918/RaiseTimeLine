import { useState, type MouseEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import type { Post } from '../../../api/posts'
import { Avatar } from '../../../components/Avatar'
import { UserLink } from '../../../components/UserLink'
import { formatDetail, formatRelative } from '../formatTime'
import { linkify } from '../linkify'
import { DeletePostDialog } from './DeletePostDialog'
import { EditPostDialog } from './EditPostDialog'
import { LikeButton } from './LikeButton'
import { PostImages } from './PostImages'

/**
 * 投稿カード（S03・S04、F03・F05・F06）。
 *
 * - 本文をクリックすると投稿詳細へ移る（詳細画面では移らない）。画像は押すと拡大表示する（F04）
 * - 自分の投稿だけ「…」メニュー（編集・削除）を出す
 * - 💬 コメント数を押すと投稿詳細へ移る（F08）。いいねは LikeButton（F07）
 * - アイコン・表示名・@username を押すと投稿者のプロフィールへ移る（F11）
 */
export function PostCard({
  post,
  detail = false,
  onDeleted,
}: {
  post: Post
  detail?: boolean
  onDeleted?: () => void
}) {
  const navigate = useNavigate()
  const [menuOpen, setMenuOpen] = useState(false)
  const [dialog, setDialog] = useState<'edit' | 'delete' | null>(null)

  const openDetail = (e: MouseEvent) => {
    // 文字を選択しただけのときは移らない
    if (detail || window.getSelection()?.toString()) return
    if ((e.target as HTMLElement).closest('a, button')) return
    navigate(`/posts/${post.id}`)
  }

  return (
    <article
      aria-label={`${post.author.displayName}さんの投稿`}
      onClick={openDetail}
      className={`flex gap-3 border-b border-line px-4 py-3 ${detail ? '' : 'cursor-pointer hover:bg-hover'}`}
    >
      <UserLink
        username={post.author.username}
        label={`${post.author.displayName}さんのプロフィール`}
        className="self-start"
      >
        <Avatar user={post.author} />
      </UserLink>
      <div className="min-w-0 flex-1">
        <header className="flex items-start gap-1 text-[15px]">
          <p className="min-w-0 flex-1 truncate">
            <UserLink username={post.author.username} className="hover:underline">
              <span className="font-bold">{post.author.displayName}</span>{' '}
              <span className="text-sub">@{post.author.username}</span>
            </UserLink>
            {!detail && (
              <>
                <span className="text-sub"> · </span>
                <time
                  dateTime={post.createdAt}
                  title={formatDetail(post.createdAt)}
                  className="text-sub"
                >
                  {formatRelative(post.createdAt)}
                </time>
              </>
            )}
            {post.editedAt && <span className="text-sub"> · 編集済み</span>}
          </p>
          {post.isMine && (
            <div className="relative">
              <button
                type="button"
                aria-label="投稿のメニュー"
                aria-haspopup="menu"
                aria-expanded={menuOpen}
                onClick={() => setMenuOpen((v) => !v)}
                className="-my-1 rounded-full px-2 py-1 text-sub hover:bg-primary/10 hover:text-primary"
              >
                …
              </button>
              {menuOpen && (
                <>
                  {/* メニューの外をクリックしたら閉じる */}
                  <button
                    type="button"
                    aria-hidden
                    tabIndex={-1}
                    className="fixed inset-0 z-10 cursor-default"
                    onClick={() => setMenuOpen(false)}
                  />
                  <div
                    role="menu"
                    className="absolute right-0 z-20 w-36 overflow-hidden rounded-lg border border-line bg-white shadow-lg"
                  >
                    <button
                      type="button"
                      role="menuitem"
                      onClick={() => {
                        setMenuOpen(false)
                        setDialog('edit')
                      }}
                      className="block w-full px-4 py-2 text-left hover:bg-hover"
                    >
                      編集
                    </button>
                    <button
                      type="button"
                      role="menuitem"
                      onClick={() => {
                        setMenuOpen(false)
                        setDialog('delete')
                      }}
                      className="block w-full px-4 py-2 text-left text-danger hover:bg-hover"
                    >
                      削除
                    </button>
                  </div>
                </>
              )}
            </div>
          )}
        </header>
        {post.content && (
          <p
            className={`break-words whitespace-pre-wrap ${detail ? 'mt-2 text-[17px]' : 'text-[15px]'}`}
          >
            {linkify(post.content)}
          </p>
        )}
        <PostImages images={post.images} />
        {detail && (
          <p className="mt-3 text-sm text-sub">
            <time dateTime={post.createdAt}>{formatDetail(post.createdAt)}</time>
          </p>
        )}
        <div className="mt-2 flex gap-12 text-sm text-sub">
          <Link
            to={`/posts/${post.id}`}
            aria-label={`コメント ${post.commentCount}件`}
            className="hover:text-primary"
          >
            💬 {post.commentCount}
          </Link>
          <LikeButton post={post} />
        </div>
      </div>

      {dialog === 'edit' && <EditPostDialog post={post} onClose={() => setDialog(null)} />}
      {dialog === 'delete' && (
        <DeletePostDialog postId={post.id} onClose={() => setDialog(null)} onDeleted={onDeleted} />
      )}
    </article>
  )
}
