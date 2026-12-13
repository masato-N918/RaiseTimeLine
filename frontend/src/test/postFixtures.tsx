import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { App } from '../App'
import type { Comment } from '../api/comments'
import type { Post } from '../api/posts'
import { AuthProvider } from '../features/auth/AuthProvider'
import { authBody, json } from './fakeApi'

/** 投稿・いいね・コメントの画面テストで共通に使うデータと描画。ログインユーザは taro_dev。 */

export const TIMELINE = 'GET /timeline?type=all&limit=20'
export const refresh = { 'POST /auth/refresh': () => json(200, authBody()) }

export function post(id: number, overrides: Partial<Post> = {}): Post {
  return {
    id,
    content: `投稿${id}`,
    images: [],
    author: { username: 'hanako', displayName: 'はなこ', avatarUrl: null },
    likeCount: 0,
    commentCount: 0,
    likedByMe: false,
    isMine: false,
    createdAt: new Date(Date.now() - 3 * 60_000).toISOString(),
    editedAt: null,
    ...overrides,
  }
}

export const mine = (id: number, overrides: Partial<Post> = {}) =>
  post(id, {
    author: { username: 'taro_dev', displayName: 'たろう', avatarUrl: null },
    isMine: true,
    ...overrides,
  })

export function comment(id: number, postId: number, overrides: Partial<Comment> = {}): Comment {
  return {
    id,
    postId,
    content: `コメント${id}`,
    author: { username: 'hanako', displayName: 'はなこ', avatarUrl: null },
    isMine: false,
    createdAt: new Date(Date.now() - 60_000).toISOString(),
    ...overrides,
  }
}

export const page = <T,>(items: T[], nextCursor: string | null = null) =>
  json(200, { items, nextCursor })

/** 投稿詳細のコメント一覧（先頭ページ）の API キー。 */
export const commentsKey = (postId: number) => `GET /posts/${postId}/comments?limit=20`

export function renderApp(path = '/') {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return queryClient
}
