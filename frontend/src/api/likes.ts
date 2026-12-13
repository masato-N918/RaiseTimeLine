import { apiFetch } from './client'
import type { Page } from './posts'
import type { UserListItem } from './users'

/** いいね API（docs/05_api.md A30〜A32、F07）。 */

/** A30・A31 のレスポンス。 */
export type LikeStatus = { postId: number; likeCount: number; likedByMe: boolean }

/** A30: いいねする。何度送っても件数は増えない（冪等）。 */
export function likePost(postId: number): Promise<LikeStatus> {
  return apiFetch<LikeStatus>(`/posts/${postId}/likes/me`, { method: 'PUT' })
}

/** A31: いいねを取り消す。いいねしていなくても成功する（冪等）。 */
export function unlikePost(postId: number): Promise<LikeStatus> {
  return apiFetch<LikeStatus>(`/posts/${postId}/likes/me`, { method: 'DELETE' })
}

/** A32: いいねしたユーザ一覧（いいねした日時の新しい順）。cursor は前回の nextCursor をそのまま送る。 */
export function getLikers(postId: number, cursor?: string): Promise<Page<UserListItem>> {
  const params = new URLSearchParams({ limit: '20' })
  if (cursor) {
    params.set('cursor', cursor)
  }
  return apiFetch<Page<UserListItem>>(`/posts/${postId}/likes?${params}`)
}
