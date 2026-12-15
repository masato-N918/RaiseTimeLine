import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { getFollowList, type FollowListKind } from '../api/follows'
import { getProfile } from '../api/users'
import { InfiniteScrollFooter, LoadError } from '../components/InfiniteScroll'
import { followKeys } from '../features/follows/queries'
import { profileKeys } from '../features/users/keys'
import { UserListItem } from '../features/users/components/UserListItem'

/** 404 などのクライアントエラーは再試行しない。 */
const retry = (count: number, error: Error) =>
  !(error instanceof ApiError && error.status < 500) && count < 2

const TABS: { kind: FollowListKind; label: string }[] = [
  { kind: 'following', label: 'フォロー中' },
  { kind: 'followers', label: 'フォロワー' },
]

/**
 * S07 フォロー中一覧／S08 フォロワー一覧（F10）。フォローした日時の新しい順に 20 件ずつ。
 * 各行のフォローボタンは「自分から見た」状態で、自分の行には出さない。行を押すとそのユーザのプロフィールへ（F11）。
 */
export function FollowListPage({ kind }: { kind: FollowListKind }) {
  const navigate = useNavigate()
  const username = (useParams().username ?? '').toLowerCase()
  // ヘッダに表示名を出すため（プロフィールから来たときはキャッシュにある）
  const profile = useQuery({
    queryKey: profileKeys.detail(username),
    queryFn: () => getProfile(username),
    retry,
  })
  const query = useInfiniteQuery({
    queryKey: followKeys.list(username, kind),
    queryFn: ({ pageParam }) => getFollowList(username, kind, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
    retry,
  })
  const notFound = [profile.error, query.error].some(
    (e) => e instanceof ApiError && e.code === 'USER_NOT_FOUND',
  )

  return (
    <>
      <header className="sticky top-0 z-20 border-b border-line bg-white/85 backdrop-blur">
        <div className="flex items-center gap-4 px-4 py-2">
          <button
            type="button"
            aria-label="戻る"
            onClick={() =>
              window.history.length > 1 ? navigate(-1) : navigate(`/users/${username}`)
            }
            className="rounded-full px-2 py-1 text-xl hover:bg-hover"
          >
            ←
          </button>
          <div className="min-w-0">
            <h1 className="truncate text-xl font-bold">
              {profile.data?.displayName ?? `@${username}`}
            </h1>
            <p className="text-[13px] text-sub">@{username}</p>
          </div>
        </div>
        <nav aria-label="フォロー中・フォロワー" className="flex">
          {TABS.map((tab) => (
            <Link
              key={tab.kind}
              to={`/users/${username}/${tab.kind}`}
              replace
              aria-current={tab.kind === kind ? 'page' : undefined}
              className={`flex-1 py-3 text-center hover:bg-hover ${
                tab.kind === kind
                  ? 'font-bold shadow-[inset_0_-4px_0_var(--color-primary)]'
                  : 'text-sub'
              }`}
            >
              {tab.label}
            </Link>
          ))}
        </nav>
      </header>
      {notFound ? (
        <section className="px-4 py-12 text-center">
          <p className="mb-2 text-xl font-bold">このアカウントは存在しません</p>
          <Link to="/" className="rounded-full bg-primary px-5 py-2 font-bold text-white">
            タイムラインへ
          </Link>
        </section>
      ) : query.isPending ? (
        <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
      ) : query.isError ? (
        <LoadError onRetry={() => void query.refetch()} />
      ) : query.data.pages[0].items.length === 0 ? (
        <p className="px-4 py-10 text-center text-sub">
          {kind === 'following' ? 'まだ誰もフォローしていません' : 'まだフォロワーはいません'}
        </p>
      ) : (
        <>
          <ul aria-label={kind === 'following' ? 'フォロー中のユーザ' : 'フォロワー'}>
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
