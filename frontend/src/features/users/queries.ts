import { useMutation, useQueryClient } from '@tanstack/react-query'
import { deleteAvatar, updateMe, uploadAvatar, type Profile } from '../../api/users'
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

/**
 * 自分のアイコンを変える（file）か既定に戻す（null）（F09 A53・A54）。成功したら、プロフィール・
 * サイドメニュー・読み込み済みの自分の投稿とコメントのアイコンを差し替える。
 */
export function useChangeAvatar() {
  const queryClient = useQueryClient()
  const { user, updateUser } = useAuth()
  return useMutation({
    mutationFn: async (file: File | null) =>
      file ? (await uploadAvatar(file)).avatarUrl : (await deleteAvatar(), null),
    onSuccess: (avatarUrl: string | null) => {
      if (!user) {
        return
      }
      const summary = { ...user, avatarUrl }
      queryClient.setQueryData<Profile>(profileKeys.detail(user.username), (profile) =>
        profile ? { ...profile, avatarUrl } : profile,
      )
      updateUser(summary)
      updateAuthorEverywhere(queryClient, summary)
    },
  })
}
