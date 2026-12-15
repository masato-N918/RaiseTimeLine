import { apiFetch } from './client'
import type { Page } from './posts'
import type { UserListItem } from './users'

/** フォロー API（docs/05_api.md A60〜A63、F10）。 */

/** A60・A61 のレスポンス。関係はログイン中のユーザから見た値。 */
export type FollowStatus = {
  username: string
  isFollowing: boolean
  isFollowedBy: boolean
  followerCount: number
}

/** フォロー中一覧（following）かフォロワー一覧（followers）か。 */
export type FollowListKind = 'following' | 'followers'

const path = (username: string) => `/users/${encodeURIComponent(username)}`

/** A60: フォローする。何度送ってもフォロワー数は増えない（冪等）。 */
export function followUser(username: string): Promise<FollowStatus> {
  return apiFetch<FollowStatus>(`${path(username)}/follow`, { method: 'PUT' })
}

/** A61: フォローを解除する。フォローしていなくても成功する（冪等）。 */
export function unfollowUser(username: string): Promise<FollowStatus> {
  return apiFetch<FollowStatus>(`${path(username)}/follow`, { method: 'DELETE' })
}

/** A62・A63: フォロー中一覧・フォロワー一覧（フォローした日時の新しい順）。 */
export function getFollowList(
  username: string,
  kind: FollowListKind,
  cursor?: string,
): Promise<Page<UserListItem>> {
  const params = new URLSearchParams({ limit: '20' })
  if (cursor) {
    params.set('cursor', cursor)
  }
  return apiFetch<Page<UserListItem>>(`${path(username)}/${kind}?${params}`)
}
