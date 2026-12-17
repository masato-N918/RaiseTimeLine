import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useEffect, useState, type ChangeEvent } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { ApiError } from '../api/client'
import { getProfile, type Profile } from '../api/users'
import { Avatar } from '../components/Avatar'
import { FormError, Field, TextArea, TextInput } from '../components/form'
import { LoadError } from '../components/InfiniteScroll'
import { applyApiError } from '../features/auth/applyApiError'
import { useAuth } from '../features/auth/authContext'
import { CharCounter } from '../features/posts/components/CharCounter'
import { countChars, normalizeContent } from '../features/posts/content'
import { profileKeys } from '../features/users/keys'
import { AVATAR_TYPES, validateAvatar } from '../features/users/avatar'
import { useChangeAvatar, useUpdateProfile } from '../features/users/queries'
import {
  MAX_BIO_LENGTH,
  profileSchema,
  type ProfileFormInput,
  type ProfileFormOutput,
} from '../features/users/schemas'

const FIELDS = ['displayName', 'bio'] as const

/** アイコン欄の状態。保存を押すまでサーバには送らない。 */
type AvatarChange =
  { kind: 'keep' } | { kind: 'new'; file: File; previewUrl: string } | { kind: 'remove' }

/**
 * S06 プロフィール編集（F09）。アイコン・表示名・自己紹介を変えられる。編集できるのは自分だけ（API も /users/me）。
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
  const changeAvatar = useChangeAvatar()
  const [avatar, setAvatar] = useState<AvatarChange>({ kind: 'keep' })
  const [avatarError, setAvatarError] = useState<string>()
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
    setAvatarError(undefined)
    // アイコン（A53・A54）を先に送り、成功したら表示名・自己紹介（A52）を送る
    if (avatar.kind !== 'keep') {
      try {
        await changeAvatar.mutateAsync(avatar.kind === 'new' ? avatar.file : null)
        setAvatar({ kind: 'keep' }) // 後の A52 が失敗してやり直すとき、同じ画像を二重に送らない
      } catch (error) {
        const detail = error instanceof ApiError && error.details.find((d) => d.field === 'avatar')
        if (detail) {
          setAvatarError(detail.message)
        } else {
          setFormError(error instanceof ApiError ? error.message : 'エラーが発生しました')
        }
        return
      }
    }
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
        <AvatarField
          profile={profile}
          change={avatar}
          error={avatarError}
          onChange={(change) => {
            setAvatar(change)
            setAvatarError(undefined)
          }}
          onError={setAvatarError}
        />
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

/** アイコン欄（S06）。選んだ画像をプレビューし、「削除」で既定のアイコンに戻す。 */
function AvatarField({
  profile,
  change,
  error,
  onChange,
  onError,
}: {
  profile: Profile
  change: AvatarChange
  error?: string
  onChange: (change: AvatarChange) => void
  onError: (message: string) => void
}) {
  const avatarUrl =
    change.kind === 'new' ? change.previewUrl : change.kind === 'remove' ? null : profile.avatarUrl

  // プレビュー用の URL は、別の画像を選んだり画面を離れたりしたら解放する
  useEffect(() => {
    if (change.kind === 'new') {
      return () => URL.revokeObjectURL(change.previewUrl)
    }
  }, [change])

  const onSelect = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.currentTarget.files?.[0]
    event.currentTarget.value = '' // 同じファイルを選び直しても change が起きるようにする
    if (!file) {
      return
    }
    const message = validateAvatar(file)
    if (message) {
      onError(message)
      return
    }
    onChange({ kind: 'new', file, previewUrl: URL.createObjectURL(file) })
  }

  return (
    <div className="mb-4">
      <p className="mb-1 text-sm font-bold">
        アイコン
        <span className="ml-1 text-xs font-normal text-sub">（JPEG・PNG・WebP、2MB以下）</span>
      </p>
      <div className="flex items-center gap-3">
        <span data-testid="avatar-preview">
          <Avatar user={{ ...profile, avatarUrl }} size={72} />
        </span>
        <label className="cursor-pointer rounded-full border border-line px-4 py-1.5 text-sm font-bold hover:bg-hover has-focus-visible:ring-2 has-focus-visible:ring-primary">
          画像を変更
          <input
            type="file"
            accept={AVATAR_TYPES.join(',')}
            onChange={onSelect}
            aria-invalid={!!error || undefined}
            aria-describedby={error ? 'avatar-error' : undefined}
            className="sr-only"
          />
        </label>
        {avatarUrl && (
          <button
            type="button"
            onClick={() => onChange(profile.avatarUrl ? { kind: 'remove' } : { kind: 'keep' })}
            className="rounded-full px-3 py-1.5 text-sm font-bold text-danger hover:bg-hover"
          >
            削除
          </button>
        )}
      </div>
      {error && (
        <p id="avatar-error" className="mt-1 text-[13px] text-danger">
          {error}
        </p>
      )}
    </div>
  )
}
