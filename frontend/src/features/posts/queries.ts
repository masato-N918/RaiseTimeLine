import {
  useMutation,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import { createPost, deletePost, updatePost, type Page, type Post } from '../../api/posts'

/** 投稿・タイムラインのクエリキーと、作成・編集・削除のあとのキャッシュ更新。 */

export const postKeys = {
  timeline: ['timeline', 'all'] as const,
  newCount: (since: number) => ['timeline', 'all', 'new-count', since] as const,
  detail: (postId: number) => ['post', postId] as const,
}

export type TimelineData = InfiniteData<Page<Post>, string | undefined>

function updateTimeline(
  queryClient: QueryClient,
  update: (items: Post[], pageIndex: number) => Post[],
) {
  queryClient.setQueryData<TimelineData>(postKeys.timeline, (data) =>
    data
      ? { ...data, pages: data.pages.map((page, i) => ({ ...page, items: update(page.items, i) })) }
      : data,
  )
}

/** タイムラインを最新から読み直す（1ページ目だけ取り直す。読み込み済みの全ページは取り直さない）。 */
export function reloadTimeline(queryClient: QueryClient) {
  return queryClient.resetQueries({ queryKey: postKeys.timeline, exact: true })
}

/** 投稿する。成功したらタイムラインの先頭に追加する（F03 5章）。 */
export function useCreatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: createPost,
    onSuccess: (post) => {
      queryClient.setQueryData(postKeys.detail(post.id), post)
      updateTimeline(queryClient, (items, i) =>
        i === 0 && !items.some((p) => p.id === post.id) ? [post, ...items] : items,
      )
    },
  })
}

/** 本文を編集する（F05）。一覧と詳細のキャッシュを新しい内容に置き換える。 */
export function useUpdatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ postId, content }: { postId: number; content: string }) =>
      updatePost(postId, content),
    onSuccess: (post) => {
      queryClient.setQueryData(postKeys.detail(post.id), post)
      updateTimeline(queryClient, (items) => items.map((p) => (p.id === post.id ? post : p)))
    },
  })
}

/** 投稿を削除する（F05）。一覧から取り除く。 */
export function useDeletePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (postId: number) => deletePost(postId),
    onSuccess: (_, postId) => {
      updateTimeline(queryClient, (items) => items.filter((p) => p.id !== postId))
      queryClient.removeQueries({ queryKey: postKeys.detail(postId) })
    },
  })
}
