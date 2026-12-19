import { useInfiniteQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import { searchUsers } from '../api/users'
import { InfiniteScrollFooter, LoadError } from '../components/InfiniteScroll'
import {
  isKeywordTooLong,
  KEYWORD_TOO_LONG,
  normalizeKeyword,
  searchKeys,
} from '../features/search/keyword'
import { UserListItem } from '../features/users/components/UserListItem'

/** 入力が止まってから検索するまでの待ち時間（F12 5章）。 */
const DEBOUNCE_MS = 300

/**
 * S11 ユーザ検索（F12）。ユーザID・表示名の部分一致で、20 件ずつ下端で続きを読む。
 *
 * - 入力が 300ms 止まったら URL の ?q= を書き換え、検索は URL のキーワードで行う（再読み込みや戻るで同じ結果を出す）
 * - URL は履歴を増やさないよう置き換える（戻るでプロフィールから検索結果に戻れる）
 * - 行は S07 と同じ UserListItem（押すとプロフィール、その場でフォローできる。自分の行にはボタンなし）
 */
export function SearchPage() {
  const [params, setParams] = useSearchParams()
  const urlQuery = params.get('q') ?? ''
  const [input, setInput] = useState(urlQuery)

  // 「検索」メニューを押し直したときなど、外から URL が変わったら入力欄もそろえる
  const [prevUrlQuery, setPrevUrlQuery] = useState(urlQuery)
  if (urlQuery !== prevUrlQuery) {
    setPrevUrlQuery(urlQuery)
    setInput(urlQuery)
  }

  useEffect(() => {
    if (input === urlQuery) return
    const timer = setTimeout(
      () => setParams(input ? { q: input } : {}, { replace: true }),
      DEBOUNCE_MS,
    )
    return () => clearTimeout(timer)
  }, [input, urlQuery, setParams])

  const keyword = normalizeKeyword(urlQuery)
  const tooLong = isKeywordTooLong(keyword)

  const clear = () => {
    setInput('')
    setParams({}, { replace: true })
  }

  return (
    <>
      <header className="sticky top-0 z-20 border-b border-line bg-white/85 px-4 py-2 backdrop-blur">
        <h1 className="sr-only">ユーザ検索</h1>
        <div className="flex items-center gap-2 rounded-full border border-input bg-white px-4 focus-within:border-primary">
          <span aria-hidden="true">🔍</span>
          <input
            type="search"
            aria-label="ユーザを検索"
            placeholder="ユーザIDや名前で検索"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            // スマートフォンで「検索」キーを押したときに画面を送らない
            onKeyDown={(e) => e.key === 'Enter' && e.preventDefault()}
            autoFocus={!urlQuery}
            className="min-w-0 flex-1 bg-transparent py-2 outline-none [&::-webkit-search-cancel-button]:hidden"
          />
          {input && (
            <button
              type="button"
              aria-label="入力を消す"
              onClick={clear}
              className="rounded-full px-1 text-sub hover:text-text"
            >
              ×
            </button>
          )}
        </div>
        {tooLong && (
          <p role="alert" className="mt-1 px-4 text-sm text-danger">
            {KEYWORD_TOO_LONG}
          </p>
        )}
      </header>
      {keyword === '' ? (
        <p className="px-4 py-10 text-center text-sub">ユーザIDや名前で検索できます</p>
      ) : tooLong ? null : (
        <SearchResults keyword={keyword} />
      )}
    </>
  )
}

function SearchResults({ keyword }: { keyword: string }) {
  const query = useInfiniteQuery({
    queryKey: searchKeys.result(keyword),
    queryFn: ({ pageParam }) => searchUsers(keyword, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  })

  if (query.isPending) {
    return <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
  }
  if (query.isError) {
    return <LoadError onRetry={() => void query.refetch()} />
  }
  const users = query.data.pages.flatMap((page) => page.items)
  if (users.length === 0) {
    return (
      <p className="px-4 py-10 text-center break-words text-sub">
        "{keyword}" に一致するユーザは見つかりませんでした
      </p>
    )
  }
  return (
    <>
      <ul aria-label="検索結果">
        {users.map((user) => (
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
  )
}
