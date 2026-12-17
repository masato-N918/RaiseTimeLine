import { apiFetch, type UserSummary } from './client'

/** 投稿・タイムライン API（docs/05_api.md A10〜A13・A20・A21）。 */

export type PostImage = { url: string; sortOrder: number; width: number; height: number }

/** 投稿オブジェクト（docs/05_api.md 2章）。 */
export type Post = {
  id: number
  content: string
  images: PostImage[]
  author: UserSummary
  likeCount: number
  commentCount: number
  likedByMe: boolean
  isMine: boolean
  createdAt: string
  editedAt: string | null
}

/** 一覧のレスポンス（docs/05_api.md 1.3）。nextCursor が null なら最後のページ。 */
export type Page<T> = { items: T[]; nextCursor: string | null }

/** A10 のリクエスト。images は選んだ順（F04）。 */
export type NewPost = { content: string; images: File[] }

/** A10: 投稿。画像（F04）と同時に送れるように multipart で送る。 */
export function createPost({ content, images }: NewPost): Promise<Post> {
  const form = new FormData()
  form.append('content', content)
  images.forEach((image) => form.append('images', image))
  return apiFetch<Post>('/posts', { method: 'POST', body: form })
}

/** A11: 投稿 1 件。 */
export function getPost(postId: number): Promise<Post> {
  return apiFetch<Post>(`/posts/${postId}`)
}

/** A12: 投稿の編集（本人のみ）。 */
export function updatePost(postId: number, content: string): Promise<Post> {
  return apiFetch<Post>(`/posts/${postId}`, { method: 'PATCH', body: { content } })
}

/** A13: 投稿の削除（本人のみ）。 */
export function deletePost(postId: number): Promise<void> {
  return apiFetch<void>(`/posts/${postId}`, { method: 'DELETE' })
}

/** タイムラインの種類（F06）。all＝すべて、following＝自分とフォロー中ユーザ。 */
export type TimelineType = 'all' | 'following'

/** A20: タイムライン。cursor は前回の nextCursor をそのまま送る。 */
export function getTimeline(type: TimelineType, cursor?: string): Promise<Page<Post>> {
  const params = new URLSearchParams({ type, limit: '20' })
  if (cursor) {
    params.set('cursor', cursor)
  }
  return apiFetch<Page<Post>>(`/timeline?${params}`)
}

/** A21: since（最後に取得したタイムラインの先頭の投稿 id）より新しい、他のユーザの投稿の数。最大 100。 */
export function getNewPostCount(type: TimelineType, since: number): Promise<{ count: number }> {
  return apiFetch<{ count: number }>(`/timeline/new-count?type=${type}&since=${since}`)
}
