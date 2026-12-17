import { apiFetch } from './client'
import type { Page, Post } from './posts'

/** ユーザ一覧オブジェクト（docs/05_api.md 2章。いいねしたユーザ・フォロー中・フォロワー・ユーザ検索で共通）。 */
export type UserListItem = {
  username: string
  displayName: string
  avatarUrl: string | null
  bio: string
  isMe: boolean
  /** フォロー機能（F10、M6）ができるまでは常に false。 */
  isFollowing: boolean
  /** フォロー機能（F10、M6）ができるまでは常に false。 */
  isFollowedBy: boolean
}

/** プロフィール（docs/05_api.md A50、F09 7章）。 */
export type Profile = {
  username: string
  displayName: string
  bio: string
  avatarUrl: string | null
  createdAt: string
  postCount: number
  /** フォロー機能（F10、M6）ができるまでは常に 0。 */
  followingCount: number
  /** フォロー機能（F10、M6）ができるまでは常に 0。 */
  followerCount: number
  isMe: boolean
  /** フォロー機能（F10、M6）ができるまでは常に false。 */
  isFollowing: boolean
  /** フォロー機能（F10、M6）ができるまでは常に false。 */
  isFollowedBy: boolean
}

/** A52 のリクエスト。 */
export type ProfileInput = { displayName: string; bio: string }

/** A50: プロフィール。 */
export function getProfile(username: string): Promise<Profile> {
  return apiFetch<Profile>(`/users/${encodeURIComponent(username)}`)
}

/** A51: ユーザの投稿一覧（新しい順）。cursor は前回の nextCursor をそのまま送る。 */
export function getUserPosts(username: string, cursor?: string): Promise<Page<Post>> {
  const params = new URLSearchParams({ limit: '20' })
  if (cursor) {
    params.set('cursor', cursor)
  }
  return apiFetch<Page<Post>>(`/users/${encodeURIComponent(username)}/posts?${params}`)
}

/** A52: 自分の表示名・自己紹介を変える。 */
export function updateMe(input: ProfileInput): Promise<Profile> {
  return apiFetch<Profile>('/users/me', { method: 'PATCH', body: input })
}

/** A53: 自分のアイコンを変える（multipart の avatar）。 */
export function uploadAvatar(file: File): Promise<{ avatarUrl: string }> {
  const form = new FormData()
  form.append('avatar', file)
  return apiFetch<{ avatarUrl: string }>('/users/me/avatar', { method: 'PUT', body: form })
}

/** A54: 自分のアイコンを既定に戻す。 */
export function deleteAvatar(): Promise<void> {
  return apiFetch<void>('/users/me/avatar', { method: 'DELETE' })
}
