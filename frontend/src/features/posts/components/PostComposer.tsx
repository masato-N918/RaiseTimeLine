import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { ApiError } from '../../../api/client'
import { Avatar } from '../../../components/Avatar'
import { useAuth } from '../../auth/authContext'
import { checkContent } from '../content'
import { MAX_POST_IMAGES, POST_IMAGE_TYPES, validatePostImages } from '../images'
import { useCreatePost } from '../queries'
import { CharCounter } from './CharCounter'

/** 選んだ画像と、プレビュー用の URL。 */
type SelectedImage = { file: File; previewUrl: string }

/** 投稿フォーム（S03 上部、F03・F04）。本文と画像（最大4枚）のどちらか一方があれば投稿できる。 */
export function PostComposer() {
  const { user } = useAuth()
  const [content, setContent] = useState('')
  const [images, setImages] = useState<SelectedImage[]>([])
  const [imageError, setImageError] = useState<string>()
  const createPost = useCreatePost()
  // 送信中の印。isPending は次の描画まで変わらず、その間の連打を止められないので、すぐ変わる ref でも持つ
  const submitting = useRef(false)
  const { remaining, tooLong, empty } = checkContent(content)
  // 本文も画像もない・本文が超過・送信中は押せない（二重投稿を防ぐ）
  const disabled = (empty && images.length === 0) || tooLong || createPost.isPending

  // 画面を離れたら、プレビュー用の URL を解放する
  const imagesRef = useRef(images)
  useEffect(() => {
    imagesRef.current = images
  }, [images])
  useEffect(() => () => imagesRef.current.forEach((i) => URL.revokeObjectURL(i.previewUrl)), [])

  const onSelect = (e: ChangeEvent<HTMLInputElement>) => {
    const files = [...(e.currentTarget.files ?? [])]
    e.currentTarget.value = '' // 同じファイルを選び直しても change が起きるようにする
    if (files.length === 0) return
    const message = validatePostImages(files, images.length)
    setImageError(message)
    if (message) return
    setImages([
      ...images,
      ...files.map((file) => ({ file, previewUrl: URL.createObjectURL(file) })),
    ])
  }

  const removeImage = (index: number) => {
    URL.revokeObjectURL(images[index].previewUrl)
    setImages(images.filter((_, i) => i !== index))
    setImageError(undefined)
  }

  const onSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (disabled || submitting.current) return
    submitting.current = true
    createPost.mutate(
      { content, images: images.map((i) => i.file) },
      {
        onSuccess: () => {
          images.forEach((i) => URL.revokeObjectURL(i.previewUrl))
          setContent('')
          setImages([])
        },
        onSettled: () => {
          submitting.current = false
        },
      },
    )
  }

  const error =
    imageError ??
    (createPost.error instanceof ApiError
      ? (createPost.error.details[0]?.message ?? createPost.error.message)
      : createPost.error
        ? '投稿に失敗しました'
        : undefined)

  return (
    <form onSubmit={onSubmit} className="flex gap-3 border-b border-line px-4 py-3">
      {user && <Avatar user={user} />}
      <div className="min-w-0 flex-1">
        <textarea
          aria-label="投稿の本文"
          placeholder="いまどうしてる？"
          value={content}
          onChange={(e) => setContent(e.target.value)}
          rows={3}
          className="w-full resize-none py-2 text-lg outline-none placeholder:text-sub"
        />
        {images.length > 0 && (
          <ul aria-label="添付する画像" className="mb-2 grid grid-cols-2 gap-2">
            {images.map((image, i) => (
              <li key={image.previewUrl} className="relative">
                <img
                  src={image.previewUrl}
                  alt={`添付画像${i + 1}`}
                  className="aspect-[16/10] w-full rounded-2xl border border-line object-cover"
                />
                <button
                  type="button"
                  aria-label={`添付画像${i + 1}を取り消す`}
                  onClick={() => removeImage(i)}
                  className="absolute top-1.5 left-1.5 flex size-8 items-center justify-center rounded-full bg-black/70 text-white hover:bg-black/85"
                >
                  ×
                </button>
              </li>
            ))}
          </ul>
        )}
        {error && (
          <p role="alert" className="mb-2 text-sm text-danger">
            {error}
          </p>
        )}
        <div className="flex items-center gap-3 border-t border-line pt-2">
          <label
            title={`画像を追加（最大${MAX_POST_IMAGES}枚）`}
            className={`flex size-9 items-center justify-center rounded-full has-focus-visible:ring-2 has-focus-visible:ring-primary ${
              images.length >= MAX_POST_IMAGES
                ? 'cursor-not-allowed opacity-40'
                : 'cursor-pointer hover:bg-primary/10'
            }`}
          >
            {/* 絵文字は環境によって表示が崩れるので SVG にする */}
            <svg
              aria-hidden
              viewBox="0 0 24 24"
              className="size-5 fill-none stroke-primary stroke-2"
            >
              <rect x="3" y="4" width="18" height="16" rx="2" />
              <circle cx="8.5" cy="9.5" r="1.5" />
              <path d="m21 16-5-5-9 9" />
            </svg>
            <input
              type="file"
              aria-label="画像を追加"
              accept={POST_IMAGE_TYPES.join(',')}
              multiple
              disabled={images.length >= MAX_POST_IMAGES || createPost.isPending}
              onChange={onSelect}
              className="sr-only"
            />
          </label>
          <span className="ml-auto">
            <CharCounter remaining={remaining} />
          </span>
          <button
            type="submit"
            disabled={disabled}
            className="rounded-full bg-primary px-4 py-1.5 font-bold text-white hover:bg-primary-dark disabled:cursor-not-allowed disabled:opacity-50"
          >
            {createPost.isPending ? '投稿中…' : '投稿'}
          </button>
        </div>
      </div>
    </form>
  )
}
