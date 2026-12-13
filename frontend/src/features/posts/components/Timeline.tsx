import { useInfiniteQuery } from '@tanstack/react-query'
import { InfiniteScrollFooter, LoadError } from '../../../components/InfiniteScroll'
import { fetchTimelinePage, newPostsSince, postKeys } from '../queries'
import { NewPostsBanner } from './NewPostsBanner'
import { PostCard } from './PostCard'

/**
 * タイムライン「すべて」（S03、F06）。
 *
 * カーソル方式で 20 件ずつ読み込む。下端に近づいたら続きを読む（InfiniteScrollFooter）。
 */
export function Timeline() {
  const query = useInfiniteQuery({
    queryKey: postKeys.timeline,
    queryFn: ({ pageParam }) => fetchTimelinePage(pageParam),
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
  const banner = <NewPostsBanner since={newPostsSince(query.data)} />
  if (posts.length === 0) {
    return (
      <>
        {banner}
        <p className="px-4 py-10 text-center text-sub">まだ投稿がありません</p>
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
