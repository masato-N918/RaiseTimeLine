import { useInfiniteQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import type { TimelineType } from '../../../api/posts'
import { InfiniteScrollFooter, LoadError } from '../../../components/InfiniteScroll'
import { fetchTimelinePage, newPostsSince, postKeys } from '../queries'
import { NewPostsBanner } from './NewPostsBanner'
import { PostCard } from './PostCard'

/**
 * タイムライン（S03、F06）。type が all なら全ユーザ、following なら自分とフォロー中ユーザの投稿。
 *
 * カーソル方式で 20 件ずつ読み込む。下端に近づいたら続きを読む（InfiniteScrollFooter）。
 */
export function Timeline({ type }: { type: TimelineType }) {
  const query = useInfiniteQuery({
    queryKey: postKeys.timeline(type),
    queryFn: ({ pageParam }) => fetchTimelinePage(type, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
    // 新しい投稿は自動で一覧に差し込まない（F06 5章）。新着は NewPostsBanner で知らせる
    refetchOnWindowFocus: false,
  })

  if (query.isPending) {
    return <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
  }
  if (query.isError) {
    return <LoadError onRetry={() => void query.refetch()} />
  }

  const posts = query.data.pages.flatMap((page) => page.items)
  // 投稿が 0 件でも、他のユーザが投稿したら新着ボタンで知らせる
  const banner = <NewPostsBanner type={type} since={newPostsSince(query.data)} />
  if (posts.length === 0) {
    return (
      <>
        {banner}
        {type === 'following' ? (
          // まだ誰もフォローしていない人を、ユーザを見つけられる「すべて」とユーザ検索へ案内する（F06・F11・F12）
          <section className="px-4 py-10 text-center">
            <p className="mb-2 font-bold">ユーザをフォローするとここに投稿が表示されます</p>
            <p className="mb-5 text-sm text-sub">
              「すべて」タブで気になる人を見つけるか、ユーザIDや名前で検索してフォローしましょう
            </p>
            <div className="flex justify-center gap-3">
              <Link to="/" className="rounded-full bg-primary px-5 py-2 font-bold text-white">
                「すべて」を見る
              </Link>
              <Link
                to="/search"
                className="rounded-full border border-input px-5 py-2 font-bold hover:bg-hover"
              >
                ユーザを検索
              </Link>
            </div>
          </section>
        ) : (
          <p className="px-4 py-10 text-center text-sub">まだ投稿がありません</p>
        )}
      </>
    )
  }

  return (
    <>
      {banner}
      {posts.map((post) => (
        <PostCard key={post.id} post={post} />
      ))}
      <InfiniteScrollFooter
        hasNextPage={query.hasNextPage}
        isFetchingNextPage={query.isFetchingNextPage}
        isFetchNextPageError={query.isFetchNextPageError}
        fetchNextPage={query.fetchNextPage}
      />
    </>
  )
}
