import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { getProfile, getUserPosts, type Profile } from '../api/users'
import { Avatar } from '../components/Avatar'
import { InfiniteScrollFooter, LoadError } from '../components/InfiniteScroll'
import { LogoutButton } from '../components/LogoutButton'
import { FollowButton, FollowedByBadge } from '../features/follows/components/FollowButton'
import { PostCard } from '../features/posts/components/PostCard'
import { formatYearMonth } from '../features/posts/formatTime'
import { postKeys } from '../features/posts/queries'
import { profileKeys } from '../features/users/keys'

/** 404 などのクライアントエラーは再試行しない。 */
const retry = (count: number, error: Error) =>
  !(error instanceof ApiError && error.status < 500) && count < 2

/**
 * S05 プロフィール（F09）。プロフィール情報と、そのユーザの投稿一覧（新しい順、20件ずつ）。
 *
 * 他人なら フォローボタンと「フォローされています」（F10・F11）。フォロー数・フォロワー数を押すと S07・S08 へ移る。
 */
export function ProfilePage() {
  const navigate = useNavigate()
  // username は小文字で保存されているので、キャッシュのキーもそろえる
  const username = (useParams().username ?? '').toLowerCase()
  const profile = useQuery({
    queryKey: profileKeys.detail(username),
    queryFn: () => getProfile(username),
    retry,
  })
  const notFound = profile.error instanceof ApiError && profile.error.code === 'USER_NOT_FOUND'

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
        <div className="min-w-0">
          <h1 className="truncate text-xl font-bold">
            {profile.data?.displayName ?? 'プロフィール'}
          </h1>
          {profile.data && (
            <p className="text-[13px] text-sub">{profile.data.postCount} 件の投稿</p>
          )}
        </div>
      </header>
      {notFound ? (
        <section className="px-4 py-12 text-center">
          <p className="mb-2 text-xl font-bold">このアカウントは存在しません</p>
          <p className="mb-6 text-sub">ユーザIDが間違っていないか確認してください</p>
          <Link to="/" className="rounded-full bg-primary px-5 py-2 font-bold text-white">
            タイムラインへ
          </Link>
        </section>
      ) : profile.isPending ? (
        <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
      ) : profile.isError ? (
        <LoadError onRetry={() => void profile.refetch()} />
      ) : (
        <>
          <ProfileHeader profile={profile.data} />
          <UserPosts username={username} />
        </>
      )}
    </>
  )
}

function ProfileHeader({ profile }: { profile: Profile }) {
  return (
    <section aria-label="プロフィール" className="border-b border-line px-4 pt-4 pb-3">
      <div className="mb-3 flex items-start justify-between gap-3">
        <Avatar user={profile} size={88} />
        {profile.isMe ? (
          // スマートフォンは幅が狭いので文字を少し小さくし、それでも入らなければボタンごと次の行へ回す（文字の途中で改行しない）
          <div className="flex flex-wrap justify-end gap-2">
            <Link
              to="/settings/profile"
              className="rounded-full border border-input px-3 py-1.5 text-sm font-bold whitespace-nowrap hover:bg-hover sm:px-4 sm:text-base"
            >
              プロフィールを編集
            </Link>
            {/* スマートフォンはサイドメニューがないので、ログアウトはここに出す（docs/03_screens.md 1章） */}
            <LogoutButton className="rounded-full border border-input px-3 py-1.5 text-sm font-bold whitespace-nowrap hover:bg-hover disabled:opacity-50 sm:hidden" />
          </div>
        ) : (
          <FollowButton user={profile} />
        )}
      </div>
      <p className="text-xl font-bold break-words">{profile.displayName}</p>
      <p className="text-sub">
        @{profile.username}
        <FollowedByBadge user={profile} />
      </p>
      {profile.bio && (
        <p className="mt-3 text-[15px] break-words whitespace-pre-wrap">{profile.bio}</p>
      )}
      <p className="mt-3 text-sm text-sub">
        📅 <time dateTime={profile.createdAt}>{formatYearMonth(profile.createdAt)}</time>に登録
      </p>
      <p className="mt-2 flex flex-wrap gap-x-5 text-sm">
        <span>
          <b>{profile.postCount}</b> <span className="text-sub">投稿</span>
        </span>
        <Link to={`/users/${profile.username}/following`} className="hover:underline">
          <b>{profile.followingCount}</b> <span className="text-sub">フォロー中</span>
        </Link>
        <Link to={`/users/${profile.username}/followers`} className="hover:underline">
          <b>{profile.followerCount}</b> <span className="text-sub">フォロワー</span>
        </Link>
      </p>
    </section>
  )
}

/** そのユーザの投稿一覧。タイムラインと同じカード・同じページング（F09 5章）。 */
function UserPosts({ username }: { username: string }) {
  const query = useInfiniteQuery({
    queryKey: postKeys.userPosts(username),
    queryFn: ({ pageParam }) => getUserPosts(username, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
    retry,
  })

  if (query.isPending) {
    return <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
  }
  if (query.isError) {
    return <LoadError onRetry={() => void query.refetch()} />
  }

  const posts = query.data.pages.flatMap((page) => page.items)
  if (posts.length === 0) {
    return <p className="px-4 py-10 text-center text-sub">まだ投稿がありません</p>
  }
  return (
    <>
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
