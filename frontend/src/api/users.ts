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
