import {
  useMutation,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import { followUser, unfollowUser, type FollowListKind, type FollowStatus } from '../../api/follows'
import type { Page } from '../../api/posts'
import type { Profile, UserListItem } from '../../api/users'
import { useAuth } from '../auth/authContext'
import { postKeys } from '../posts/queries'
import { searchKeys } from '../search/keyword'
import { profileKeys } from '../users/keys'

/** フォロー（F10）のクエリキーと、フォロー・解除のあとのキャッシュ更新。 */

export const followKeys = {
  all: ['follow-list'] as const,
  user: (username: string) => ['follow-list', username] as const,
  list: (username: string, kind: FollowListKind) => ['follow-list', username, kind] as const,
}

type UserListData = InfiniteData<Page<UserListItem>, string | undefined>

/**
 * ユーザ一覧のキャッシュ：フォロー中一覧・フォロワー一覧（['follow-list', …]）、ユーザ検索の結果（['user-search', …]）と、
 * いいねしたユーザ一覧（['post', id, 'likes']）。
 */
const isUserList = (key: readonly unknown[]) =>
  key[0] === followKeys.all[0] ||
  key[0] === searchKeys.all[0] ||
  (key[0] === 'post' && key[2] === 'likes')

/** プロフィールと、読み込み済みのユーザ一覧に出ている username の行を書き換える。 */
function updateUserEverywhere(
  queryClient: QueryClient,
  username: string,
  updateProfile: (p: Profile) => Profile,
  updateItem: (u: UserListItem) => UserListItem,
) {
  queryClient.setQueryData<Profile>(profileKeys.detail(username), (p) => (p ? updateProfile(p) : p))
  queryClient.setQueriesData<UserListData>({ predicate: (q) => isUserList(q.queryKey) }, (data) =>
    data
      ? {
          ...data,
          pages: data.pages.map((page) => ({
            ...page,
            items: page.items.map((u) => (u.username === username ? updateItem(u) : u)),
          })),
        }
      : data,
  )
}

/** フォロー状態を切り替える。フォロワー数は状態が変わったときだけ ±1 する（同じ操作の二重反映を防ぐ）。 */
function setFollowing(queryClient: QueryClient, username: string, following: boolean) {
  updateUserEverywhere(
    queryClient,
    username,
    (p) =>
      p.isFollowing === following
        ? p
        : {
            ...p,
            isFollowing: following,
            followerCount: Math.max(0, p.followerCount + (following ? 1 : -1)),
          },
    (u) => ({ ...u, isFollowing: following }),
  )
}

/**
 * フォロー・解除（F10）。押した直後に表示とフォロワー数を切り替え（楽観的更新）、失敗したら元に戻す。
 *
 * 成功したらサーバの値（フォロワー数・フォローされているか）に合わせる。ただし、その間に同じ相手をもう一度押していたら、
 * 後の操作の表示を古い応答で上書きしないよう、最後の操作の応答だけを反映する（いいねと同じ）。
 * 「フォロー中」タイムラインと自分のフォロー数・フォロー中一覧は中身が変わるので、次に開いたときに取り直す。
 */
export function useToggleFollow() {
  const queryClient = useQueryClient()
  const { user } = useAuth()
  const mutationKey = ['follow'] as const
  return useMutation({
    mutationKey,
    mutationFn: ({ username, follow }: { username: string; follow: boolean }) =>
      follow ? followUser(username) : unfollowUser(username),
    onMutate: async ({ username, follow }) => {
      // 取得中のプロフィールがあれば止める（古い値で楽観的更新を上書きされないように）
      await queryClient.cancelQueries({ queryKey: profileKeys.detail(username), exact: true })
      setFollowing(queryClient, username, follow)
    },
    onError: (_error, { username, follow }) => {
      setFollowing(queryClient, username, !follow)
    },
    onSuccess: (status: FollowStatus) => {
      const pending = queryClient
        .getMutationCache()
        .findAll({ mutationKey, status: 'pending' })
        .filter((m) => (m.state.variables as { username: string }).username === status.username)
      if (pending.length > 1) return
      updateUserEverywhere(
        queryClient,
        status.username,
        (p) => ({
          ...p,
          isFollowing: status.isFollowing,
          isFollowedBy: status.isFollowedBy,
          followerCount: status.followerCount,
        }),
        (u) => ({ ...u, isFollowing: status.isFollowing, isFollowedBy: status.isFollowedBy }),
      )
      void queryClient.invalidateQueries({ queryKey: postKeys.timeline('following') })
      if (user) {
        void queryClient.invalidateQueries({ queryKey: profileKeys.detail(user.username) })
        void queryClient.invalidateQueries({ queryKey: followKeys.user(user.username) })
      }
    },
  })
}
