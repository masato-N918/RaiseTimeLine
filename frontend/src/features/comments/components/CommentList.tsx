import { useInfiniteQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getComments, type Comment } from '../../../api/comments'
import { Avatar } from '../../../components/Avatar'
import { UserLink } from '../../../components/UserLink'
import { InfiniteScrollFooter, LoadError } from '../../../components/InfiniteScroll'
import { formatDetail, formatRelative } from '../../posts/formatTime'
import { linkify } from '../../posts/linkify'
import { commentKeys } from '../queries'
import { DeleteCommentDialog } from './DeleteCommentDialog'

/** コメント一覧（S04、F08）。古い順に 20 件ずつ読み込む。 */
export function CommentList({ postId }: { postId: number }) {
  const query = useInfiniteQuery({
    queryKey: commentKeys.list(postId),
    queryFn: ({ pageParam }) => getComments(postId, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  })

  if (query.isPending) {
    return <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
  }
  if (query.isError) {
    return <LoadError onRetry={() => void query.refetch()} />
  }

  const comments = query.data.pages.flatMap((page) => page.items)
  if (comments.length === 0) {
    return <p className="px-4 py-10 text-center text-sub">まだコメントはありません</p>
  }

  return (
    <>
      <ul aria-label="コメント">
        {comments.map((comment) => (
          <CommentItem key={comment.id} comment={comment} />
        ))}
      </ul>
      <InfiniteScrollFooter
        hasNextPage={query.hasNextPage}
        isFetchingNextPage={query.isFetchingNextPage}
        isFetchNextPageError={query.isFetchNextPageError}
        fetchNextPage={query.fetchNextPage}
      />
    </>
  )
}

/** コメント 1 件。自分のコメントだけ削除ボタンを出す。本文は linkify でエスケープして表示する（NFR-04）。 */
function CommentItem({ comment }: { comment: Comment }) {
  const [deleting, setDeleting] = useState(false)

  return (
    <li
      aria-label={`${comment.author.displayName}さんのコメント`}
      className="flex gap-3 border-b border-line px-4 py-3"
    >
      <UserLink
        username={comment.author.username}
        label={`${comment.author.displayName}さんのプロフィール`}
        className="self-start"
      >
        <Avatar user={comment.author} />
      </UserLink>
      <div className="min-w-0 flex-1">
        <header className="flex items-start gap-1 text-[15px]">
          <p className="min-w-0 flex-1 truncate">
            <UserLink username={comment.author.username} className="hover:underline">
              <span className="font-bold">{comment.author.displayName}</span>{' '}
              <span className="text-sub">@{comment.author.username}</span>
            </UserLink>
            <span className="text-sub"> · </span>
            <time
              dateTime={comment.createdAt}
              title={formatDetail(comment.createdAt)}
              className="text-sub"
            >
              {formatRelative(comment.createdAt)}
            </time>
          </p>
          {comment.isMine && (
            <button
              type="button"
              onClick={() => setDeleting(true)}
              className="-my-1 rounded-full px-2 py-1 text-sm text-sub hover:bg-danger/10 hover:text-danger"
            >
              削除
            </button>
          )}
        </header>
        <p className="text-[15px] break-words whitespace-pre-wrap">{linkify(comment.content)}</p>
      </div>
      {deleting && (
        <DeleteCommentDialog
          postId={comment.postId}
          commentId={comment.id}
          onClose={() => setDeleting(false)}
        />
      )}
    </li>
  )
}
