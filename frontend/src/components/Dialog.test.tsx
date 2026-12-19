import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Dialog } from './Dialog'

/** モーダルダイアログ（編集モーダル・削除確認、F05）。 */

function renderDialog(children = <button type="button">削除する</button>) {
  const onClose = vi.fn()
  const onParentClick = vi.fn()
  render(
    // 投稿カードの「クリックで詳細へ移る」に当たる親
    <div onClick={onParentClick}>
      <Dialog title="この投稿を削除しますか？" onClose={onClose}>
        {children}
      </Dialog>
    </div>,
  )
  return { onClose, onParentClick }
}

describe('Dialog', () => {
  it('タイトルを名前に持つモーダルとして body 直下に出す', () => {
    renderDialog()

    const dialog = screen.getByRole('dialog', { name: 'この投稿を削除しますか？' })
    expect(dialog).toHaveAttribute('aria-modal', 'true')
    expect(dialog.parentElement?.parentElement).toBe(document.body)
  })

  it('開いたら最初の入力欄にフォーカスする（編集モーダル：本文欄の後ろにボタン）', () => {
    renderDialog(
      <>
        <textarea aria-label="本文" />
        <button type="button">キャンセル</button>
      </>,
    )

    expect(screen.getByRole('textbox', { name: '本文' })).toHaveFocus()
  })

  it('入力欄がなければ、押せる最初のボタンにフォーカスする', () => {
    renderDialog(
      <>
        <button type="button" disabled>
          保存中
        </button>
        <button type="button">キャンセル</button>
      </>,
    )

    expect(screen.getByRole('button', { name: 'キャンセル' })).toHaveFocus()
  })

  it('Esc で閉じる', async () => {
    const user = userEvent.setup()
    const { onClose } = renderDialog()

    await user.keyboard('{Escape}')

    expect(onClose).toHaveBeenCalledTimes(1)
  })

  it('背景のクリックで閉じる。クリックは親（投稿カード）へ伝えない', async () => {
    const user = userEvent.setup()
    const { onClose, onParentClick } = renderDialog()

    await user.click(screen.getByRole('dialog').parentElement!)

    expect(onClose).toHaveBeenCalledTimes(1)
    expect(onParentClick).not.toHaveBeenCalled()
  })

  it('ダイアログの中のクリックでは閉じず、親へも伝えない', async () => {
    const user = userEvent.setup()
    const { onClose, onParentClick } = renderDialog()

    await user.click(screen.getByRole('button', { name: '削除する' }))

    expect(onClose).not.toHaveBeenCalled()
    expect(onParentClick).not.toHaveBeenCalled()
  })
})
