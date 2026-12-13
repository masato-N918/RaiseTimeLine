import {
  useMutation,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import {
  createPost,
  deletePost,
  getTimeline,
  updatePost,
  type Page,
  type Post,
} from '../../api/posts'

/** 投稿・タイムラインのクエリキーと、作成・編集・削除のあとのキャッシュ更新。 */

export const postKeys = {
  timeline: ['timeline', 'all'] as const,
  newCount: (since: number) => ['timeline', 'all', 'new-count', since] as const,
  detail: (postId: number) => ['post', postId] as const,
}

/**
 * タイムラインの 1 ページ。最初のページには、サーバから取得した時点の先頭の投稿 id（fetchedTopId）を持たせる。
 * 自分の投稿は投稿した時点で一覧の先頭に足すので、新着の基準には「一覧の先頭」ではなくこの値を使う
 * （一覧の先頭を使うと、自分の投稿より前に入っていた他のユーザの投稿を数えられなくなる）。
 */
export type TimelinePage = Page<Post> & { fetchedTopId?: number }

export type TimelineData = InfiniteData<TimelinePage, string | undefined>

/** タイムラインの 1 ページを取得する。最初のページなら fetchedTopId を付ける。 */
export async function fetchTimelinePage(cursor: string | undefined): Promise<TimelinePage> {
  const page = await getTimeline(cursor)
  return cursor === undefined ? { ...page, fetchedTopId: page.items[0]?.id ?? 0 } : page
}

/** 新着件数の基準（since）。最後にサーバから取得したときの先頭の投稿 id。 */
export function newPostsSince(data: { pages: TimelinePage[] }): number {
  return data.pages[0]?.fetchedTopId ?? 0
}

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
