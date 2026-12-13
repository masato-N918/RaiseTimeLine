import { useInfiniteQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { getLikers } from '../api/likes'
import { InfiniteScrollFooter, LoadError } from '../components/InfiniteScroll'
import { postKeys } from '../features/posts/queries'
import { UserListItem } from '../features/users/components/UserListItem'

/** S09 いいねしたユーザ一覧（F07）。いいねした日時の新しい順。 */
export function LikersPage() {
  const navigate = useNavigate()
  const postId = Number(useParams().postId)
  const valid = Number.isSafeInteger(postId) && postId > 0
  const query = useInfiniteQuery({
    queryKey: [...postKeys.detail(postId), 'likes'],
    queryFn: ({ pageParam }) => getLikers(postId, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
    enabled: valid,
    retry: (count, error) => !(error instanceof ApiError && error.status < 500) && count < 2,
  })
  const notFound =
    !valid || (query.error instanceof ApiError && query.error.code === 'POST_NOT_FOUND')

  return (
    <>
      <header className="sticky top-0 z-20 flex items-center gap-4 border-b border-line bg-white/85 px-4 py-2 backdrop-blur">
        <button
          type="button"
          aria-label="戻る"
          onClick={() => (window.history.length > 1 ? navigate(-1) : navigate(`/posts/${postId}`))}
          className="rounded-full px-2 py-1 text-xl hover:bg-hover"
        >
          ←
        </button>
        <h1 className="text-xl font-bold">いいねしたユーザ</h1>
      </header>
      {notFound ? (
        <section className="px-4 py-12 text-center">
          <p className="mb-4 text-sub">この投稿は存在しないか、削除されました</p>
          <Link to="/" className="rounded-full bg-primary px-5 py-2 font-bold text-white">
            タイムラインへ
          </Link>
        </section>
      ) : query.isPending ? (
        <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
      ) : query.isError ? (
        <LoadError onRetry={() => void query.refetch()} />
      ) : query.data.pages[0].items.length === 0 ? (
        <p className="px-4 py-10 text-center text-sub">まだいいねしたユーザはいません</p>
      ) : (
        <>
          <ul aria-label="いいねしたユーザ">
            {query.data.pages
              .flatMap((page) => page.items)
              .map((user) => (
                <UserListItem key={user.username} user={user} />
              ))}
          </ul>
          <InfiniteScrollFooter
            hasNextPage={query.hasNextPage}
            isFetchingNextPage={query.isFetchingNextPage}
            isFetchNextPageError={query.isFetchNextPageError}
            fetchNextPage={query.fetchNextPage}
          />
        </>
      )}
    </>
  )
}
