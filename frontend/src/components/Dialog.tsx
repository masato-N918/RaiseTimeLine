import { useEffect, useId, useRef, type ReactNode } from 'react'
import { createPortal } from 'react-dom'

/**
 * モーダルダイアログ（編集モーダル・削除確認、F05）。
 * Esc・背景のクリックで閉じる。開いたら最初の入力欄（なければボタン）にフォーカスする。
 * body 直下に描画する。React のイベントはポータルでも親へ伝わるので、クリックは外へ伝えない
 * （投稿カードの「クリックで詳細へ移る」が動かないように）。
 */
export function Dialog({
  title,
  onClose,
  children,
}: {
  title: string
  onClose: () => void
  children: ReactNode
}) {
  const titleId = useId()
  const panelRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  useEffect(() => {
    const target = panelRef.current?.querySelector<HTMLElement>('textarea, button:not([disabled])')
    target?.focus()
  }, [])

  return createPortal(
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-black/40 px-4 pt-[15vh]"
      onClick={(e) => {
        e.stopPropagation()
        onClose()
      }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className="w-full max-w-[480px] rounded-2xl bg-white p-5 shadow-lg"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 id={titleId} className="mb-3 text-lg font-bold">
          {title}
        </h2>
        {children}
      </div>
    </div>,
    document.body,
  )
}
