import { useEffect, useRef } from 'react'

/**
 * カーソル方式の一覧の末尾（タイムライン・コメント一覧・ユーザ一覧で共通）。
 *
 * 末尾に置いた番兵が画面に近づいたら（IntersectionObserver）続きを読む。
 * IntersectionObserver がない環境では「さらに読み込む」ボタンで読む。
 */
export function InfiniteScrollFooter({
  hasNextPage,
  isFetchingNextPage,
  isFetchNextPageError,
  fetchNextPage,
}: {
  hasNextPage: boolean
  isFetchingNextPage: boolean
  isFetchNextPageError: boolean
  fetchNextPage: () => unknown
}) {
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

  return (
    <>
      <div ref={sentinelRef} />
      {isFetchNextPageError ? (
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

/** 読み込みに失敗したときの表示と再試行ボタン。 */
export function LoadError({ onRetry }: { onRetry: () => void }) {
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
