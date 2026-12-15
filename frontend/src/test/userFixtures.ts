import type { Profile, UserListItem } from '../api/users'

/** プロフィール・ユーザ一覧の画面テストで共通に使うデータ。ログインユーザは taro_dev（表示名「たろう」）。 */

export function profile(username: string, overrides: Partial<Profile> = {}): Profile {
  return {
    username,
    displayName: username === 'taro_dev' ? 'たろう' : 'はなこ',
    bio: '',
    avatarUrl: null,
    createdAt: '2026-11-01T00:00:00Z',
    postCount: 0,
    followingCount: 0,
    followerCount: 0,
    isMe: username === 'taro_dev',
    isFollowing: false,
    isFollowedBy: false,
    ...overrides,
  }
}

export function listUser(username: string, overrides: Partial<UserListItem> = {}): UserListItem {
  return {
    username,
    displayName: username,
    avatarUrl: null,
    bio: '',
    isMe: username === 'taro_dev',
    isFollowing: false,
    isFollowedBy: false,
    ...overrides,
  }
}

export const userPostsKey = (username: string) => `GET /users/${username}/posts?limit=20`
