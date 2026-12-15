import {
  useMutation,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import type { UserSummary } from '../../api/client'
import { likePost, unlikePost } from '../../api/likes'
import {
  createPost,
  deletePost,
  getTimeline,
  updatePost,
  type Page,
  type Post,
  type TimelineType,
} from '../../api/posts'
import { profileKeys } from '../users/keys'

/** 投稿・タイムラインのクエリキーと、作成・編集・削除・いいねのあとのキャッシュ更新。 */

export const postKeys = {
  timeline: (type: TimelineType) => ['timeline', type] as const,
  newCount: (type: TimelineType, since: number) => ['timeline', type, 'new-count', since] as const,
  detail: (postId: number) => ['post', postId] as const,
  /** プロフィール画面のユーザの投稿一覧（F09）。 */
  allUserPosts: ['user-posts'] as const,
  userPosts: (username: string) => ['user-posts', username] as const,
}

/** ユーザの投稿一覧のキャッシュ（タイムラインと違い、fetchedTopId は持たない）。 */
export type PostListData = InfiniteData<Page<Post>, string | undefined>

/**
 * タイムラインの 1 ページ。最初のページには、サーバから取得した時点の先頭の投稿 id（fetchedTopId）を持たせる。
 * 自分の投稿は投稿した時点で一覧の先頭に足すので、新着の基準には「一覧の先頭」ではなくこの値を使う
 * （一覧の先頭を使うと、自分の投稿より前に入っていた他のユーザの投稿を数えられなくなる）。
 */
export type TimelinePage = Page<Post> & { fetchedTopId?: number }

export type TimelineData = InfiniteData<TimelinePage, string | undefined>

/** タイムラインの 1 ページを取得する。最初のページなら fetchedTopId を付ける。 */
export async function fetchTimelinePage(
  type: TimelineType,
  cursor: string | undefined,
): Promise<TimelinePage> {
  const page = await getTimeline(type, cursor)
  return cursor === undefined ? { ...page, fetchedTopId: page.items[0]?.id ?? 0 } : page
}

/** 新着件数の基準（since）。最後にサーバから取得したときの先頭の投稿 id。 */
export function newPostsSince(data: { pages: TimelinePage[] }): number {
  return data.pages[0]?.fetchedTopId ?? 0
}

function mapPages<D extends PostListData>(
  data: D | undefined,
  update: (items: Post[], pageIndex: number) => Post[],
): D | undefined {
  return data
    ? { ...data, pages: data.pages.map((page, i) => ({ ...page, items: update(page.items, i) })) }
    : data
}

const TIMELINE_TYPES: TimelineType[] = ['all', 'following']

/** タイムライン（すべて・フォロー中）と、読み込み済みのすべてのユーザの投稿一覧を書き換える。 */
function updatePostLists(
  queryClient: QueryClient,
  update: (items: Post[], pageIndex: number) => Post[],
) {
  for (const type of TIMELINE_TYPES) {
    queryClient.setQueryData<TimelineData>(postKeys.timeline(type), (data) =>
      mapPages(data, update),
    )
  }
  queryClient.setQueriesData<PostListData>({ queryKey: postKeys.allUserPosts }, (data) =>
    mapPages(data, update),
  )
}

/**
 * 1 件の投稿を、タイムライン・ユーザの投稿一覧・投稿詳細のキャッシュで書き換える（いいね数・コメント数の反映）。
 * 同じ投稿が複数の画面に出ていても表示がずれないようにする。
 */
export function updatePostEverywhere(
  queryClient: QueryClient,
  postId: number,
  update: (post: Post) => Post,
) {
  updatePostLists(queryClient, (items) => items.map((p) => (p.id === postId ? update(p) : p)))
  queryClient.setQueryData<Post>(postKeys.detail(postId), (post) => (post ? update(post) : post))
}

/**
 * プロフィールを編集したあと、読み込み済みの投稿・コメントの投稿者の表示名・アイコンを新しくする（F09 受け入れ条件）。
 * 画面を開き直したときは取り直すので、ここでは今のキャッシュだけ書き換える。
 */
export function updateAuthorEverywhere(queryClient: QueryClient, author: UserSummary) {
  const replace = <T extends { author: UserSummary }>(item: T): T =>
    item.author.username === author.username ? { ...item, author } : item
  updatePostLists(queryClient, (items) => items.map(replace))
  // 投稿詳細（['post', id]）
  queryClient.setQueriesData<Post>(
    { predicate: (q) => q.queryKey[0] === 'post' && q.queryKey.length === 2 },
    (post) => (post ? replace(post) : post),
  )
  // コメント一覧（['post', id, 'comments']、comments/queries の commentKeys.list）
  queryClient.setQueriesData<InfiniteData<Page<{ author: UserSummary }>>>(
    { predicate: (q) => q.queryKey[0] === 'post' && q.queryKey[2] === 'comments' },
    (data) =>
      data
        ? { ...data, pages: data.pages.map((p) => ({ ...p, items: p.items.map(replace) })) }
        : data,
  )
}

/** タイムラインを最新から読み直す（1ページ目だけ取り直す。読み込み済みの全ページは取り直さない）。 */
export function reloadTimeline(queryClient: QueryClient, type: TimelineType) {
  return queryClient.resetQueries({ queryKey: postKeys.timeline(type), exact: true })
}

/** 投稿する。成功したらタイムラインの先頭に追加する（F03 5章）。 */
export function useCreatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: createPost,
    onSuccess: (post) => {
      queryClient.setQueryData(postKeys.detail(post.id), post)
      const prepend = (items: Post[], i: number) =>
        i === 0 && !items.some((p) => p.id === post.id) ? [post, ...items] : items
      // 自分の投稿は「すべて」にも「フォロー中」にも出る
      for (const type of TIMELINE_TYPES) {
        queryClient.setQueryData<TimelineData>(postKeys.timeline(type), (data) =>
          mapPages(data, prepend),
        )
      }
      queryClient.setQueryData<PostListData>(postKeys.userPosts(post.author.username), (data) =>
        mapPages(data, prepend),
      )
      // 投稿数を取り直す
      void queryClient.invalidateQueries({ queryKey: profileKeys.detail(post.author.username) })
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
      updatePostLists(queryClient, (items) => items.map((p) => (p.id === post.id ? post : p)))
    },
  })
}

/** 投稿を削除する（F05）。一覧から取り除く。 */
export function useDeletePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (postId: number) => deletePost(postId),
    onSuccess: (_, postId) => {
      updatePostLists(queryClient, (items) => items.filter((p) => p.id !== postId))
      queryClient.removeQueries({ queryKey: postKeys.detail(postId) })
      // 投稿数を取り直す（削除できるのは自分の投稿だけだが、どのプロフィールかはここでは分からないのでまとめて）
      void queryClient.invalidateQueries({ queryKey: profileKeys.all })
    },
  })
}

/**
 * いいね・取り消し（F07）。押した直後に表示を切り替え（楽観的更新／NFR-41）、失敗したら元に戻す。
 *
 * 成功したらサーバの件数に合わせる。ただし、その間に同じ投稿をもう一度押していたら、
 * 後の操作の表示を古い応答で上書きしないよう、最後の操作の応答だけを反映する。
 */
export function useToggleLike() {
  const queryClient = useQueryClient()
  const mutationKey = ['like'] as const
  return useMutation({
    mutationKey,
    mutationFn: ({ postId, like }: { postId: number; like: boolean }) =>
      like ? likePost(postId) : unlikePost(postId),
    onMutate: async ({ postId, like }) => {
      // 取得中の投稿詳細があれば止める（古い値で楽観的更新を上書きされないように）
      await queryClient.cancelQueries({ queryKey: postKeys.detail(postId), exact: true })
      updatePostEverywhere(queryClient, postId, (p) =>
        p.likedByMe === like
          ? p
          : { ...p, likedByMe: like, likeCount: Math.max(0, p.likeCount + (like ? 1 : -1)) },
      )
    },
    onError: (_error, { postId, like }) => {
      updatePostEverywhere(queryClient, postId, (p) =>
        p.likedByMe !== like
          ? p
          : { ...p, likedByMe: !like, likeCount: Math.max(0, p.likeCount + (like ? -1 : 1)) },
      )
    },
    onSuccess: (status) => {
      // 同じ投稿へのいいね操作がまだ残っていれば、その応答を待つ
      const pending = queryClient
        .getMutationCache()
        .findAll({ mutationKey, status: 'pending' })
        .filter((m) => (m.state.variables as { postId: number }).postId === status.postId)
      if (pending.length > 1) return
      updatePostEverywhere(queryClient, status.postId, (p) => ({
        ...p,
        likeCount: status.likeCount,
        likedByMe: status.likedByMe,
      }))
    },
  })
}
