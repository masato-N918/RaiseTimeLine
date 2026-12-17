import { useState, type FormEvent } from 'react'
import { ApiError } from '../../../api/client'
import type { Post } from '../../../api/posts'
import { Dialog } from '../../../components/Dialog'
import { checkContent, normalizeContent } from '../content'
import { useUpdatePost } from '../queries'
import { CharCounter } from './CharCounter'

/** 投稿の編集モーダル（F05）。編集できるのは本文だけ。 */
export function EditPostDialog({ post, onClose }: { post: Post; onClose: () => void }) {
  const [content, setContent] = useState(post.content)
  const updatePost = useUpdatePost()
  const { remaining, tooLong, empty } = checkContent(content)
  const unchanged = normalizeContent(content) === post.content
  // 画像は変えられないので、画像のない投稿では本文が必須（画像があれば空にできる）
  const disabled =
    (empty && post.images.length === 0) || tooLong || unchanged || updatePost.isPending

  const onSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (disabled) return
    updatePost.mutate({ postId: post.id, content }, { onSuccess: onClose })
  }

  const error =
    updatePost.error instanceof ApiError
      ? (updatePost.error.details[0]?.message ?? updatePost.error.message)
      : updatePost.error
        ? '保存に失敗しました'
        : undefined

  return (
    <Dialog title="投稿を編集" onClose={onClose}>
      <form onSubmit={onSubmit}>
        <textarea
          aria-label="投稿の本文"
          value={content}
          onChange={(e) => setContent(e.target.value)}
          rows={5}
          className="w-full resize-none rounded-md border border-input p-3 outline-none focus:border-primary"
        />
        {error && (
          <p role="alert" className="mt-1 text-sm text-danger">
            {error}
          </p>
        )}
        <div className="mt-3 flex items-center justify-end gap-3">
          <CharCounter remaining={remaining} />
          <button
            type="button"
            onClick={onClose}
            className="rounded-full border border-input px-4 py-1.5 font-bold hover:bg-hover"
          >
            キャンセル
          </button>
          <button
            type="submit"
            disabled={disabled}
            className="rounded-full bg-primary px-4 py-1.5 font-bold text-white hover:bg-primary-dark disabled:cursor-not-allowed disabled:opacity-50"
          >
            {updatePost.isPending ? '保存中…' : '保存'}
          </button>
        </div>
      </form>
    </Dialog>
  )
}
