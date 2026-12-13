import { useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { getPost } from '../api/posts'
import { CommentComposer } from '../features/comments/components/CommentComposer'
import { CommentList } from '../features/comments/components/CommentList'
import { PostCard } from '../features/posts/components/PostCard'
import { postKeys } from '../features/posts/queries'

/** S04 投稿詳細（F03・F08）。投稿の下にコメント入力欄とコメント一覧（古い順）を出す。 */
export function PostDetailPage() {
  const navigate = useNavigate()
  const postId = Number(useParams().postId)
  const valid = Number.isSafeInteger(postId) && postId > 0
  const query = useQuery({
    queryKey: postKeys.detail(postId),
    queryFn: () => getPost(postId),
    enabled: valid,
    // 404 などのクライアントエラーは再試行しない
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
          onClick={() => (window.history.length > 1 ? navigate(-1) : navigate('/'))}
          className="rounded-full px-2 py-1 text-xl hover:bg-hover"
        >
          ←
        </button>
        <h1 className="text-xl font-bold">投稿</h1>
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
        <div role="alert" className="px-4 py-8 text-center">
          <p className="mb-3 text-sub">読み込みに失敗しました</p>
          <button
            type="button"
            onClick={() => void query.refetch()}
            className="rounded-full bg-primary px-4 py-1.5 text-sm font-bold text-white"
          >
            再試行
          </button>
        </div>
      ) : (
        <>
          <PostCard post={query.data} detail onDeleted={() => navigate('/', { replace: true })} />
          <CommentComposer postId={postId} />
          <CommentList postId={postId} />
        </>
      )}
    </>
  )
}
