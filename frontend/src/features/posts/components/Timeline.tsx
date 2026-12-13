import { useInfiniteQuery } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { fetchTimelinePage, newPostsSince, postKeys } from '../queries'
import { NewPostsBanner } from './NewPostsBanner'
import { PostCard } from './PostCard'

/**
 * タイムライン「すべて」（S03、F06）。
 *
 * カーソル方式で 20 件ずつ読み込む。一覧の末尾に置いた番兵が画面に近づいたら（IntersectionObserver）
 * 続きを読む。IntersectionObserver がない環境では「さらに読み込む」ボタンで読む。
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
  const { hasNextPage, isFetchingNextPage, fetchNextPage } = query
  const sentinelRef = useRef<HTMLDivElement>(null)
  const canObserve = typeof IntersectionObserver !== 'undefined'

  useEffect(() => {
    const el = sentinelRef.current
    if (!el || !canObserve) return
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting && hasNextPage && !isFetchingNextPage) {
          void fetchNextPage()
        }
      },
      // 下端の少し手前から先読みする
      { rootMargin: '400px' },
    )
    observer.observe(el)
    return () => observer.disconnect()
  }, [canObserve, hasNextPage, isFetchingNextPage, fetchNextPage])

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
      <div ref={sentinelRef} />
      {query.isFetchNextPageError ? (
        <LoadError onRetry={() => void fetchNextPage()} />
      ) : isFetchingNextPage ? (
        <p className="px-4 py-6 text-center text-sub">読み込み中…</p>
      ) : hasNextPage && !canObserve ? (
        <div className="px-4 py-4 text-center">
          <button
            type="button"
            onClick={() => void fetchNextPage()}
            className="rounded-full border border-input px-4 py-1.5 text-sm font-bold hover:bg-hover"
          >
            さらに読み込む
          </button>
        </div>
      ) : null}
    </>
  )
}

function LoadError({ onRetry }: { onRetry: () => void }) {
  return (
    <div role="alert" className="px-4 py-8 text-center">
      <p className="mb-3 text-sub">読み込みに失敗しました</p>
      <button
        type="button"
        onClick={onRetry}
        className="rounded-full bg-primary px-4 py-1.5 text-sm font-bold text-white hover:bg-primary-dark"
      >
        再試行
      </button>
    </div>
  )
}
