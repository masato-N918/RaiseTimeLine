import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { getProfile, type Profile } from '../api/users'
import { FormError, Field, TextArea, TextInput } from '../components/form'
import { LoadError } from '../components/InfiniteScroll'
import { applyApiError } from '../features/auth/applyApiError'
import { useAuth } from '../features/auth/authContext'
import { CharCounter } from '../features/posts/components/CharCounter'
import { countChars, normalizeContent } from '../features/posts/content'
import { profileKeys } from '../features/users/keys'
import { useUpdateProfile } from '../features/users/queries'
import {
  MAX_BIO_LENGTH,
  profileSchema,
  type ProfileFormInput,
  type ProfileFormOutput,
} from '../features/users/schemas'

const FIELDS = ['displayName', 'bio'] as const

/**
 * S06 プロフィール編集（F09）。表示名と自己紹介を変えられる。編集できるのは自分だけ（API も /users/me）。
 *
 * アイコンの変更は画像保存の仕組み（S3）と一緒に作る。
 */
export function ProfileEditPage() {
  const { user } = useAuth()
  const username = user!.username
  const profile = useQuery({
    queryKey: profileKeys.detail(username),
    queryFn: () => getProfile(username),
  })

  if (profile.isPending) {
    return <p className="px-4 py-8 text-center text-sub">読み込み中…</p>
  }
  if (profile.isError) {
    return <LoadError onRetry={() => void profile.refetch()} />
  }
  return <ProfileForm profile={profile.data} />
}

function ProfileForm({ profile }: { profile: Profile }) {
  const navigate = useNavigate()
  const updateProfile = useUpdateProfile()
  const [formError, setFormError] = useState<string>()
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isSubmitting },
  } = useForm<ProfileFormInput, unknown, ProfileFormOutput>({
    resolver: zodResolver(profileSchema),
    defaultValues: { displayName: profile.displayName, bio: profile.bio },
    mode: 'onSubmit',
    reValidateMode: 'onChange',
  })
  const backToProfile = () => navigate(`/users/${profile.username}`)
  const remaining =
    MAX_BIO_LENGTH - countChars(normalizeContent(useWatch({ control, name: 'bio' })))

  const onSubmit = handleSubmit(async (values) => {
    setFormError(undefined)
    try {
      await updateProfile.mutateAsync(values)
      backToProfile()
    } catch (error) {
      setFormError(applyApiError(error, FIELDS, setError))
    }
  })

  return (
    <form onSubmit={onSubmit} noValidate aria-label="プロフィールを編集">
      <header className="sticky top-0 z-20 flex items-center gap-4 border-b border-line bg-white/85 px-4 py-2 backdrop-blur">
        <button
          type="button"
          aria-label="キャンセル"
          onClick={backToProfile}
          className="rounded-full px-2 py-1 text-xl hover:bg-hover"
        >
          ×
        </button>
        <h1 className="flex-1 text-xl font-bold">プロフィールを編集</h1>
        <button
          type="submit"
          disabled={isSubmitting}
          className="rounded-full bg-text px-4 py-1.5 font-bold text-white disabled:opacity-50"
        >
          {isSubmitting ? '保存中…' : '保存'}
        </button>
      </header>
      <div className="px-4 py-4">
        <FormError message={formError} />
        <Field label="表示名" hint="（1〜50文字）" error={errors.displayName?.message}>
          {(p) => <TextInput {...p} autoComplete="nickname" {...register('displayName')} />}
        </Field>
        <Field label="自己紹介" hint="（160文字以内）" error={errors.bio?.message}>
          {(p) => <TextArea {...p} rows={4} {...register('bio')} />}
        </Field>
        <p className="-mt-2 text-right">
          <CharCounter remaining={remaining} />
        </p>
      </div>
    </form>
  )
}
