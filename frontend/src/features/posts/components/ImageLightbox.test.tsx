import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { PostImage } from '../../../api/posts'
import { ImageLightbox } from './ImageLightbox'

/**
 * 画像の拡大表示（F04）。投稿カードからの通しの操作（画像を押して開く・← → ・Esc）は postImages.test.tsx で確かめている。
 * ここではボタンでの操作と、端の画像での矢印キーを確かめる。
 */

const images: PostImage[] = [1, 2, 3].map((n) => ({
  url: `https://cdn.example.com/posts/${n}.png`,
  sortOrder: n - 1,
  width: 100,
  height: 100,
}))

function renderLightbox(index: number) {
  const onChange = vi.fn()
  const onClose = vi.fn()
  const onParentClick = vi.fn()
  render(
    <div onClick={onParentClick}>
      <ImageLightbox images={images} index={index} onChange={onChange} onClose={onClose} />
    </div>,
  )
  return { onChange, onClose, onParentClick }
}

describe('ImageLightbox（F04）', () => {
  it('何枚目かを名前に持ち、開いたら「閉じる」にフォーカスする', () => {
    renderLightbox(1)

    expect(screen.getByRole('dialog', { name: '画像 2 / 3' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: '画像 2 / 3' })).toHaveAttribute('src', images[1].url)
    expect(screen.getByRole('button', { name: '閉じる' })).toHaveFocus()
  })

  it('前後のボタンで移る。クリックは投稿カードへ伝えない', async () => {
    const user = userEvent.setup()
    const { onChange, onClose, onParentClick } = renderLightbox(1)

    await user.click(screen.getByRole('button', { name: '前の画像' }))
    expect(onChange).toHaveBeenLastCalledWith(0)
    await user.click(screen.getByRole('button', { name: '次の画像' }))
    expect(onChange).toHaveBeenLastCalledWith(2)

    expect(onClose).not.toHaveBeenCalled()
    expect(onParentClick).not.toHaveBeenCalled()
  })

  it.each([
    { index: 0, hidden: '前の画像', key: '{ArrowLeft}' },
    { index: 2, hidden: '次の画像', key: '{ArrowRight}' },
  ])('$index 枚目では「$hidden」を出さず、$key でも移らない', async ({ index, hidden, key }) => {
    const user = userEvent.setup()
    const { onChange } = renderLightbox(index)

    expect(screen.queryByRole('button', { name: hidden })).toBeNull()
    await user.keyboard(key)

    expect(onChange).not.toHaveBeenCalled()
  })

  it('×・背景のクリックで閉じ、画像のクリックでは閉じない', async () => {
    const user = userEvent.setup()
    const { onClose, onParentClick } = renderLightbox(0)

    await user.click(screen.getByRole('img'))
    expect(onClose).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: '閉じる' }))
    expect(onClose).toHaveBeenCalledTimes(1)

    await user.click(screen.getByRole('dialog'))
    expect(onClose).toHaveBeenCalledTimes(2)
    expect(onParentClick).not.toHaveBeenCalled()
  })
})
