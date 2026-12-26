import { useRef, useState, type FormEvent } from 'react'
import { ApiError } from '../../../api/client'
import { Avatar } from '../../../components/Avatar'
import { useAuth } from '../../auth/authContext'
import { CharCounter } from '../../posts/components/CharCounter'
import { checkContent } from '../../posts/content'
import { useCreateComment } from '../queries'

/** コメント入力欄（S04、F08）。本文のルールは投稿と同じ（1〜280文字）。 */
export function CommentComposer({ postId }: { postId: number }) {
  const { user } = useAuth()
  const [content, setContent] = useState('')
  const createComment = useCreateComment(postId)
  // 送信中の印。isPending が変わる前の連打を止める（PostComposer と同じ）
  const submitting = useRef(false)
  const { remaining, tooLong, empty } = checkContent(content)
  // 本文が空・超過・送信中は押せない（二重送信を防ぐ）
  const disabled = empty || tooLong || createComment.isPending

  const onSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (disabled || submitting.current) return
    submitting.current = true
    createComment.mutate(content, {
      onSuccess: () => setContent(''),
      onSettled: () => {
        submitting.current = false
      },
    })
  }

  const error = createComment.error
    ? createComment.error instanceof ApiError
      ? createComment.error.code === 'POST_NOT_FOUND'
        ? 'この投稿は削除されました'
        : (createComment.error.details[0]?.message ?? createComment.error.message)
      : 'コメントできませんでした'
    : undefined

  return (
    <form onSubmit={onSubmit} className="flex gap-3 border-b border-line px-4 py-3">
      {user && <Avatar user={user} />}
      <div className="min-w-0 flex-1">
        <textarea
          aria-label="コメントの本文"
          placeholder="コメントを入力"
          value={content}
          onChange={(e) => setContent(e.target.value)}
          rows={2}
          className="w-full resize-none py-2 outline-none placeholder:text-sub"
        />
        {error && (
          <p role="alert" className="mb-2 text-sm text-danger">
            {error}
          </p>
        )}
        <div className="flex items-center justify-end gap-3">
          {content && <CharCounter remaining={remaining} />}
          <button
            type="submit"
            disabled={disabled}
            className="rounded-full bg-primary px-4 py-1.5 font-bold text-white hover:bg-primary-dark disabled:cursor-not-allowed disabled:opacity-50"
          >
            {createComment.isPending ? '送信中…' : '送信'}
          </button>
        </div>
      </div>
    </form>
  )
}
