import {
  useMutation,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { createComment, deleteComment, type Comment } from '../../api/comments'
import type { Page } from '../../api/posts'
import { postKeys, updatePostEverywhere } from '../posts/queries'

/** コメント（F08）のクエリキーと、投稿・削除のあとのキャッシュ更新。 */

export const commentKeys = {
  list: (postId: number) => ['post', postId, 'comments'] as const,
}

export type CommentsData = InfiniteData<Page<Comment>, string | undefined>

function updateComments(
  queryClient: QueryClient,
  postId: number,
  update: (data: CommentsData) => CommentsData,
) {
  queryClient.setQueryData<CommentsData>(commentKeys.list(postId), (data) =>
    data ? update(data) : data,
  )
}

function setCommentCount(queryClient: QueryClient, postId: number, commentCount: number) {
  updatePostEverywhere(queryClient, postId, (p) => ({ ...p, commentCount }))
}

/**
 * コメントする。成功したらコメント数をサーバの値に合わせ、一覧の末尾に追加する。
 * 一覧は古い順なので、最後のページまで読み込み済みのときだけ追加する（途中なら続きを読み込んだときに出る）。
 */
export function useCreateComment(postId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (content: string) => createComment(postId, content),
    onSuccess: ({ comment, commentCount }) => {
      setCommentCount(queryClient, postId, commentCount)
      updateComments(queryClient, postId, (data) => {
        const last = data.pages.at(-1)
        if (!last || last.nextCursor !== null || last.items.some((c) => c.id === comment.id)) {
          return data
        }
        return {
          ...data,
          pages: [...data.pages.slice(0, -1), { ...last, items: [...last.items, comment] }],
        }
      })
    },
  })
}

/** 自分のコメントを削除する。一覧から取り除き、コメント数をサーバの値に合わせる。 */
export function useDeleteComment(postId: number) {
  const queryClient = useQueryClient()
  const removeFromList = (commentId: number) =>
    updateComments(queryClient, postId, (data) => ({
      ...data,
      pages: data.pages.map((page) => ({
        ...page,
        items: page.items.filter((c) => c.id !== commentId),
      })),
    }))
  return useMutation({
    mutationFn: (commentId: number) => deleteComment(commentId),
    onSuccess: ({ commentCount }, commentId) => {
      removeFromList(commentId)
      setCommentCount(queryClient, postId, commentCount)
    },
    onError: (error, commentId) => {
      // すでに削除されていた（別のタブで消したなど）なら、一覧から取り除く（F08 9章）
      if (error instanceof ApiError && error.code === 'COMMENT_NOT_FOUND') {
        removeFromList(commentId)
        // コメント数も変わっているはずなので、投稿を取り直す
        void queryClient.invalidateQueries({ queryKey: postKeys.detail(postId), exact: true })
      }
    },
  })
}
