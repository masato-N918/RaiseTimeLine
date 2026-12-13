import { useState, type FormEvent } from 'react'
import { ApiError } from '../../../api/client'
import { Avatar } from '../../../components/Avatar'
import { useAuth } from '../../auth/authContext'
import { checkContent } from '../content'
import { useCreatePost } from '../queries'
import { CharCounter } from './CharCounter'

/** 投稿フォーム（S03 上部、F03）。 */
export function PostComposer() {
  const { user } = useAuth()
  const [content, setContent] = useState('')
  const createPost = useCreatePost()
  const { remaining, tooLong, empty } = checkContent(content)
  // 本文が空・超過・送信中は押せない（二重投稿を防ぐ）
  const disabled = empty || tooLong || createPost.isPending

  const onSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (disabled) return
    createPost.mutate(content, { onSuccess: () => setContent('') })
  }

  const error =
    createPost.error instanceof ApiError
      ? (createPost.error.details[0]?.message ?? createPost.error.message)
      : createPost.error
        ? '投稿に失敗しました'
        : undefined

  return (
    <form onSubmit={onSubmit} className="flex gap-3 border-b border-line px-4 py-3">
      {user && <Avatar user={user} />}
      <div className="min-w-0 flex-1">
        <textarea
          aria-label="投稿の本文"
          placeholder="いまどうしてる？"
          value={content}
          onChange={(e) => setContent(e.target.value)}
          rows={3}
          className="w-full resize-none py-2 text-lg outline-none placeholder:text-sub"
        />
        {error && (
          <p role="alert" className="mb-2 text-sm text-danger">
            {error}
          </p>
        )}
        <div className="flex items-center justify-end gap-3 border-t border-line pt-2">
          <CharCounter remaining={remaining} />
          <button
            type="submit"
            disabled={disabled}
            className="rounded-full bg-primary px-4 py-1.5 font-bold text-white hover:bg-primary-dark disabled:cursor-not-allowed disabled:opacity-50"
          >
            {createPost.isPending ? '投稿中…' : '投稿'}
          </button>
        </div>
      </div>
    </form>
  )
}
