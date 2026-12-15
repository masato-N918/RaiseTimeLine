import { useMutation, useQueryClient } from '@tanstack/react-query'
import { updateMe, type Profile } from '../../api/users'
import { useAuth } from '../auth/authContext'
import { updateAuthorEverywhere } from '../posts/queries'
import { profileKeys } from './keys'

/**
 * 自分の表示名・自己紹介を変える（F09）。成功したら、プロフィール・サイドメニュー・
 * 読み込み済みの自分の投稿とコメントに新しい表示名を反映する。
 */
export function useUpdateProfile() {
  const queryClient = useQueryClient()
  const { updateUser } = useAuth()
  return useMutation({
    mutationFn: updateMe,
    onSuccess: (profile: Profile) => {
      queryClient.setQueryData(profileKeys.detail(profile.username), profile)
      const summary = {
        username: profile.username,
        displayName: profile.displayName,
        avatarUrl: profile.avatarUrl,
      }
      updateUser(summary)
      updateAuthorEverywhere(queryClient, summary)
    },
  })
}
