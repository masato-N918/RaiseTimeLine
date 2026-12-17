import { useEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import type { PostImage } from '../../../api/posts'

/**
 * 画像の拡大表示（F04）。Esc・背景のクリック・× で閉じ、← → で前後の画像へ移る。
 * body 直下に描画し、クリックは外へ伝えない（投稿カードの「クリックで詳細へ移る」が動かないように）。
 */
export function ImageLightbox({
  images,
  index,
  onChange,
  onClose,
}: {
  images: PostImage[]
  index: number
  onChange: (index: number) => void
  onClose: () => void
}) {
  const closeRef = useRef<HTMLButtonElement>(null)
  const hasPrev = index > 0
  const hasNext = index < images.length - 1

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
      if (e.key === 'ArrowLeft' && hasPrev) onChange(index - 1)
      if (e.key === 'ArrowRight' && hasNext) onChange(index + 1)
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [index, hasPrev, hasNext, onChange, onClose])

  useEffect(() => {
    closeRef.current?.focus()
  }, [])

  const image = images[index]
  const navButton =
    'absolute top-1/2 flex size-10 -translate-y-1/2 items-center justify-center rounded-full bg-white/15 text-xl text-white hover:bg-white/25'

  return createPortal(
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`画像 ${index + 1} / ${images.length}`}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/90 p-4"
      onClick={(e) => {
        e.stopPropagation()
        onClose()
      }}
    >
      <img
        src={image.url}
        alt={`画像 ${index + 1} / ${images.length}`}
        className="max-h-[90vh] max-w-full rounded-lg"
        onClick={(e) => e.stopPropagation()}
      />
      <button
        ref={closeRef}
        type="button"
        aria-label="閉じる"
        onClick={(e) => {
          e.stopPropagation()
          onClose()
        }}
        className="fixed top-4 left-4 flex size-9 items-center justify-center rounded-full bg-white/15 text-lg text-white hover:bg-white/25"
      >
        ×
      </button>
      {hasPrev && (
        <button
          type="button"
          aria-label="前の画像"
          onClick={(e) => {
            e.stopPropagation()
            onChange(index - 1)
          }}
          className={`${navButton} left-4`}
        >
          ‹
        </button>
      )}
      {hasNext && (
        <button
          type="button"
          aria-label="次の画像"
          onClick={(e) => {
            e.stopPropagation()
            onChange(index + 1)
          }}
          className={`${navButton} right-4`}
        >
          ›
        </button>
      )}
    </div>,
    document.body,
  )
}
