import { apiFetch, type UserSummary } from './client'
import type { Page } from './posts'

/** コメント API（docs/05_api.md A40〜A42、F08）。 */

/** コメントオブジェクト（F08 7章）。 */
export type Comment = {
  id: number
  postId: number
  content: string
  author: UserSummary
  isMine: boolean
  createdAt: string
}

/** A40: コメント一覧（古い順）。cursor は前回の nextCursor をそのまま送る。 */
export function getComments(postId: number, cursor?: string): Promise<Page<Comment>> {
  const params = new URLSearchParams({ limit: '20' })
  if (cursor) {
    params.set('cursor', cursor)
  }
  return apiFetch<Page<Comment>>(`/posts/${postId}/comments?${params}`)
}

/** A41: コメントする。commentCount は投稿後の件数。 */
export function createComment(
  postId: number,
  content: string,
): Promise<{ comment: Comment; commentCount: number }> {
  return apiFetch(`/posts/${postId}/comments`, { method: 'POST', body: { content } })
}

/** A42: コメントを削除する（本人のみ）。commentCount は削除後の件数。 */
export function deleteComment(
  commentId: number,
): Promise<{ postId: number; commentCount: number }> {
  return apiFetch(`/comments/${commentId}`, { method: 'DELETE' })
}
